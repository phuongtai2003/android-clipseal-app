package app.clipseal.trials

import android.content.Context
import android.net.wifi.SoftApConfiguration
import android.net.wifi.WifiManager
import android.net.wifi.WifiManager.LocalOnlyHotspotCallback
import android.net.wifi.WifiManager.LocalOnlyHotspotReservation
import android.os.Build
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

sealed interface HotspotState {
    data object Off : HotspotState

    data object Starting : HotspotState

    class On(val name: String, val password: String, val security: String) : HotspotState
}

class Hotspot(context: Context, private val log: TrialLog) {
    private val wifi = context.getSystemService(WifiManager::class.java)
    private var reservation: LocalOnlyHotspotReservation? = null
    private val _state = MutableStateFlow<HotspotState>(HotspotState.Off)
    val state: StateFlow<HotspotState> = _state.asStateFlow()

    fun start() {
        if (_state.value != HotspotState.Off) {
            log.add("Hotspot is already starting or on")
            return
        }
        _state.update { HotspotState.Starting }
        log.add("Hotspot requested")
        try {
            wifi.startLocalOnlyHotspot(callback, Handler(Looper.getMainLooper()))
        } catch (e: SecurityException) {
            fail("refused: ${describe(e)}")
        } catch (e: IllegalStateException) {
            fail("not possible: ${describe(e)}")
        }
    }

    fun stop() {
        val current = reservation
        if (current == null) {
            log.add("There is no running hotspot to stop")
            return
        }
        current.close()
        turnOff()
        log.add("Hotspot stopped")
    }

    private fun fail(reason: String) {
        turnOff()
        log.add("Hotspot $reason")
    }

    private fun turnOff() {
        reservation = null
        _state.update { HotspotState.Off }
    }

    private val callback = object : LocalOnlyHotspotCallback() {
        override fun onStarted(started: LocalOnlyHotspotReservation) {
            reservation = started
            val configuration = started.softApConfiguration
            val name = nameOf(configuration)
            val security = securityOf(configuration)
            _state.update { HotspotState.On(name, configuration.passphrase.orEmpty(), security) }
            log.add("Hotspot started: security $security, band ${bandOf(configuration)}")
        }

        override fun onStopped() = fail("was stopped by Android")

        override fun onFailed(reason: Int) = fail("failed with reason $reason")
    }
}

private fun nameOf(configuration: SoftApConfiguration): String {
    val bytes = configuration.wifiSsid?.bytes ?: return ""
    return bytes.toString(Charsets.UTF_8)
}

private fun securityOf(configuration: SoftApConfiguration) = when (val type = configuration.securityType) {
    SoftApConfiguration.SECURITY_TYPE_OPEN -> "Open"
    SoftApConfiguration.SECURITY_TYPE_WPA2_PSK -> "WPA2"
    SoftApConfiguration.SECURITY_TYPE_WPA3_SAE_TRANSITION -> "WPA2 or WPA3"
    SoftApConfiguration.SECURITY_TYPE_WPA3_SAE -> "WPA3"
    else -> "type $type"
}

private fun bandOf(configuration: SoftApConfiguration): String {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.BAKLAVA) return "not told before Android 16"
    val channels = configuration.channels
    return (0 until channels.size()).joinToString(" and ") {
        "${bandNames(channels.keyAt(it))} on channel ${channels.valueAt(it)}"
    }
}

private fun bandNames(bands: Int): String {
    val names = mapOf(
        SoftApConfiguration.BAND_2GHZ to "2.4 GHz",
        SoftApConfiguration.BAND_5GHZ to "5 GHz",
        SoftApConfiguration.BAND_6GHZ to "6 GHz",
        SoftApConfiguration.BAND_60GHZ to "60 GHz",
    )
    return names.filterKeys { bands and it != 0 }.values.joinToString("/")
}
