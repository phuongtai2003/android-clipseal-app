package app.clipseal.trials

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.PowerManager
import androidx.camera.core.CameraSelector
import androidx.camera.core.InitializationException
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.camera.video.AudioStats
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.RecordingStats
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private const val EXTRA_MINUTES = "minutes"
private const val CHANNEL_ID = "recording"
private const val NOTIFICATION_ID = 1
private val TIME_TO_TURN_THE_SCREEN_OFF = 20.seconds
private val RECORDER_START_LIMIT = 30.seconds
private val WAKE_LOCK_LIMIT = 60.seconds

class RecordingService :
    Service(),
    LifecycleOwner {
    private val registry = LifecycleRegistry(this)
    override val lifecycle: Lifecycle get() = registry
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val log by lazy { (application as TrialsApplication).trials.log }
    private val power by lazy { getSystemService(PowerManager::class.java) }
    private val wakeLock by lazy {
        power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "clipseal:trial").apply { setReferenceCounted(false) }
    }
    private val recorderStarted = CompletableDeferred<Unit>()
    private var recording: Recording? = null
    private var isBusy = false
    private var loggedMinutes = 0L

    override fun onBind(intent: Intent): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        registry.currentState = Lifecycle.State.CREATED
    }

    override fun onStartCommand(intent: Intent, flags: Int, startId: Int): Int {
        if (isBusy) {
            log.add("A recording is already running")
            return START_NOT_STICKY
        }
        isBusy = true
        val minutes = intent.getIntExtra(EXTRA_MINUTES, 1)
        if (goToForeground()) {
            log.add("Recording service started for $minutes min. Turn the screen off now")
            scope.launch { record(minutes) }
        } else {
            finish()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        recording?.close()
        registry.currentState = Lifecycle.State.DESTROYED
        scope.cancel()
        wakeLock.release()
        log.add("Recording service ended")
        super.onDestroy()
    }

    private fun goToForeground(): Boolean = try {
        startForeground(
            NOTIFICATION_ID,
            createNotification(),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA or
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE or
                ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE,
        )
        true
    } catch (e: SecurityException) {
        log.add("Foreground service refused: ${describe(e)}")
        false
    } catch (e: IllegalStateException) {
        log.add("Foreground service not possible: ${describe(e)}")
        false
    }

    private suspend fun record(minutes: Int) {
        wakeLock.acquire(WAKE_LOCK_LIMIT.inWholeMilliseconds)
        delay(TIME_TO_TURN_THE_SCREEN_OFF)
        val provider = try {
            ProcessCameraProvider.awaitInstance(this)
        } catch (e: InitializationException) {
            log.add("CameraX did not start: ${describe(e)}")
            finish()
            return
        }
        if (!startRecorder(provider, minutes)) {
            finish()
            return
        }
        if (withTimeoutOrNull(RECORDER_START_LIMIT) { recorderStarted.await() } == null) {
            log.add("The recorder did not start within $RECORDER_START_LIMIT")
            finish()
        }
    }

    private fun startRecorder(provider: ProcessCameraProvider, minutes: Int): Boolean = try {
        val recorder = Recorder.Builder()
            .setQualitySelector(
                QualitySelector.from(Quality.HD, FallbackStrategy.lowerQualityOrHigherThan(Quality.HD)),
            )
            .build()
        registry.currentState = Lifecycle.State.STARTED
        val camera = provider.bindToLifecycle(
            this,
            CameraSelector.DEFAULT_BACK_CAMERA,
            VideoCapture.withOutput(recorder),
        )
        camera.cameraInfo.cameraState.observe(this) {
            log.add("Camera is ${it.type}, error ${it.error?.code}")
        }
        val output = FileOutputOptions.Builder(File(trialFolder(this), "recording-${fileTimestamp()}.mp4"))
            .apply { setDurationLimitMillis(minutes.minutes.inWholeMilliseconds) }
            .build()
        recording = recorder.prepareRecording(this, output)
            .withAudioEnabled()
            .start(mainExecutor, ::onRecordEvent)
        true
    } catch (e: SecurityException) {
        log.add("Recording refused: ${describe(e)}")
        false
    } catch (e: IllegalArgumentException) {
        log.add("No usable camera: ${describe(e)}")
        false
    } catch (e: IllegalStateException) {
        log.add("Recording not possible: ${describe(e)}")
        false
    }

    private fun onRecordEvent(event: VideoRecordEvent) {
        when (event) {
            is VideoRecordEvent.Start -> {
                wakeLock.release()
                recorderStarted.complete(Unit)
                log.add("Recorder started, the screen is ${if (power.isInteractive) "on" else "off"}")
            }

            is VideoRecordEvent.Status -> logFullMinute(event.recordingStats)

            is VideoRecordEvent.Finalize -> {
                val cause = event.cause?.let { ", cause ${describe(it)}" }.orEmpty()
                val stats = describeStats(event.recordingStats)
                log.add("Recording ended: ${describeResult(event.error)}, $stats$cause")
                finish()
            }
        }
    }

    private fun logFullMinute(stats: RecordingStats) {
        val minutes = TimeUnit.NANOSECONDS.toMinutes(stats.recordedDurationNanos)
        if (minutes == loggedMinutes) return
        loggedMinutes = minutes
        log.add("Recording: ${describeStats(stats)}")
    }

    private fun finish() {
        wakeLock.release()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun createNotification(): Notification {
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.recording_channel),
            NotificationManager.IMPORTANCE_LOW,
        )
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_recording)
            .setContentTitle(getString(R.string.recording_notification))
            .setOngoing(true)
            .build()
    }

    companion object {
        fun start(context: Context, minutes: Int) {
            context.startService(Intent(context, RecordingService::class.java).putExtra(EXTRA_MINUTES, minutes))
        }
    }
}

private fun describeStats(stats: RecordingStats): String {
    val length = formatSeconds(TimeUnit.NANOSECONDS.toMillis(stats.recordedDurationNanos))
    return "$length, ${stats.numBytesRecorded} bytes, microphone ${describeAudio(stats.audioStats)}"
}

private fun describeAudio(audio: AudioStats) = when (val state = audio.audioState) {
    AudioStats.AUDIO_STATE_ACTIVE -> "active"
    AudioStats.AUDIO_STATE_DISABLED -> "disabled"
    AudioStats.AUDIO_STATE_SOURCE_SILENCED -> "silenced by Android"
    AudioStats.AUDIO_STATE_ENCODER_ERROR -> "encoder error"
    AudioStats.AUDIO_STATE_SOURCE_ERROR -> "source error"
    AudioStats.AUDIO_STATE_MUTED -> "muted"
    else -> "state $state"
}

private fun describeResult(error: Int) = when (error) {
    VideoRecordEvent.Finalize.ERROR_DURATION_LIMIT_REACHED -> "duration limit reached, as expected"
    VideoRecordEvent.Finalize.ERROR_NONE -> "stopped before the duration limit"
    VideoRecordEvent.Finalize.ERROR_INSUFFICIENT_STORAGE -> "not enough storage"
    VideoRecordEvent.Finalize.ERROR_SOURCE_INACTIVE -> "the camera stopped sending pictures"
    VideoRecordEvent.Finalize.ERROR_NO_VALID_DATA -> "no picture was recorded"
    else -> "error $error"
}
