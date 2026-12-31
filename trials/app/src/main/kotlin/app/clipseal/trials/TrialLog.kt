package app.clipseal.trials

import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.wifi.WifiManager
import android.os.Build
import java.io.File
import java.io.IOException
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class TrialLog(context: Context) {
    private val lineTime = DateTimeFormatter.ofPattern("HH:mm:ss.SSS", Locale.ROOT)
    private val file = File(trialFolder(context), "trial-${fileTimestamp()}.txt")
    private val _lines = MutableStateFlow(emptyList<String>())
    val lines: StateFlow<List<String>> = _lines.asStateFlow()

    init {
        add(describePhone(context))
        add(describePermissions(context))
    }

    @Synchronized
    fun add(text: String) {
        val line = "${LocalTime.now().format(lineTime)} $text"
        _lines.update { it + line }
        try {
            file.appendText("$line\n")
        } catch (e: IOException) {
            _lines.update { it + "The line above is not in the file: ${describe(e)}" }
        }
    }
}

fun trialFolder(context: Context): File =
    checkNotNull(context.getExternalFilesDir(null)) { "The phone's shared storage is not available" }

fun fileTimestamp(): String =
    LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss", Locale.ROOT))

fun describe(error: Throwable) = "${error.javaClass.simpleName}: ${error.message}"

fun formatSeconds(milliseconds: Long): String = String.format(Locale.ROOT, "%.1f s", milliseconds / 1000.0)

private fun describePhone(context: Context): String {
    val bluetooth = context.getSystemService(BluetoothManager::class.java)?.adapter
    val wifi = context.getSystemService(WifiManager::class.java)
    return listOf(
        "Android ${Build.VERSION.RELEASE}, API ${Build.VERSION.SDK_INT}",
        "Bluetooth on: ${bluetooth?.isEnabled}",
        "BLE advertising supported: ${bluetooth?.isMultipleAdvertisementSupported}",
        "hotspot beside Wi-Fi supported: ${wifi?.isStaApConcurrencySupported}",
        "second Wi-Fi for an app beside the usual one supported: " +
            "${wifi?.isStaConcurrencyForLocalOnlyConnectionsSupported}",
    ).joinToString("; ")
}

private fun describePermissions(context: Context): String =
    (cameraPermissions + companionPermissions).distinct().joinToString("; ", prefix = "Permissions: ") {
        val isGranted = context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED
        "${it.substringAfterLast('.')} ${if (isGranted) "granted" else "not granted"}"
    }
