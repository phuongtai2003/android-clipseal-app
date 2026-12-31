package app.clipseal.trials

import android.content.Context
import android.net.ConnectivityManager
import android.net.ConnectivityManager.NetworkCallback
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiNetworkSpecifier
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import java.net.InetAddress
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withTimeoutOrNull

enum class WifiSecurity { OPEN, WPA2, WPA3 }

class HotspotToJoin(val name: String, val password: String, val security: WifiSecurity)

data class JoinedNetwork(val network: Network, val dhcpServer: InetAddress?)

class WifiLink(context: Context, private val log: TrialLog) {
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)
    private var currentRequest: JoinCallback? = null
    private val _joined = MutableStateFlow<JoinedNetwork?>(null)
    val joined: StateFlow<JoinedNetwork?> = _joined.asStateFlow()

    suspend fun join(hotspot: HotspotToJoin): StepResult {
        val specifier = specifierFor(hotspot)
        if (specifier == null) {
            log.add("Join Wi-Fi: Android does not accept this name or password")
            return StepResult.Failed("name or password not accepted")
        }
        log.add("Join Wi-Fi: asking for the typed name with ${hotspot.security}")
        return request(wifiRequest().setNetworkSpecifier(specifier).build())
    }

    suspend fun useCurrentWifi(): StepResult {
        log.add("Use current Wi-Fi: asking for any Wi-Fi")
        return request(wifiRequest().build())
    }

    fun leave() {
        val request = currentRequest
        if (request == null) {
            log.add("There is no Wi-Fi to leave")
            return
        }
        release(request)
        log.add("Wi-Fi left")
    }

    private fun wifiRequest() = NetworkRequest.Builder()
        .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
        .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)

    private suspend fun request(networkRequest: NetworkRequest): StepResult {
        currentRequest?.let { release(it) }
        val callback = JoinCallback()
        try {
            connectivity.requestNetwork(networkRequest, callback, Handler(Looper.getMainLooper()))
        } catch (e: SecurityException) {
            log.add("Wi-Fi request refused: ${describe(e)}")
            return StepResult.Failed(describe(e))
        }
        currentRequest = callback
        val result = withTimeoutOrNull(JOIN_LIMIT) { callback.result.await() }
            ?: StepResult.Failed("not joined within $JOIN_LIMIT")
        if (result is StepResult.Failed) {
            log.add("Wi-Fi not joined: ${result.reason}")
            release(callback)
        }
        return result
    }

    private fun release(callback: JoinCallback) {
        if (currentRequest !== callback) return
        currentRequest = null
        _joined.update { null }
        connectivity.unregisterNetworkCallback(callback)
        callback.result.complete(StepResult.Failed("left before it was joined"))
    }

    private inner class JoinCallback : NetworkCallback() {
        val result = CompletableDeferred<StepResult>()
        private val start = SystemClock.elapsedRealtime()

        override fun onAvailable(network: Network) = logEvent("available as network $network")

        override fun onLinkPropertiesChanged(network: Network, properties: LinkProperties) {
            _joined.update { JoinedNetwork(network, properties.dhcpServerAddress) }
            logEvent(
                "${properties.interfaceName} has ${properties.linkAddresses}, " +
                    "DHCP server ${properties.dhcpServerAddress?.hostAddress}, routes ${properties.routes}",
            )
            result.complete(StepResult.Ok)
        }

        override fun onLost(network: Network) {
            _joined.update { null }
            logEvent("lost")
        }

        override fun onUnavailable() {
            currentRequest = null
            logEvent("unavailable")
            result.complete(StepResult.Failed("Android says unavailable"))
        }

        private fun logEvent(event: String) {
            log.add("Wi-Fi after ${formatSeconds(SystemClock.elapsedRealtime() - start)}: $event")
        }
    }
}

private val JOIN_LIMIT = 90.seconds

private fun specifierFor(hotspot: HotspotToJoin): WifiNetworkSpecifier? = try {
    val builder = WifiNetworkSpecifier.Builder().setSsid(hotspot.name)
    when (hotspot.security) {
        WifiSecurity.OPEN -> builder
        WifiSecurity.WPA2 -> builder.setWpa2Passphrase(hotspot.password)
        WifiSecurity.WPA3 -> builder.setWpa3Passphrase(hotspot.password)
    }.build()
} catch (_: IllegalArgumentException) {
    null
} catch (_: IllegalStateException) {
    null
}
