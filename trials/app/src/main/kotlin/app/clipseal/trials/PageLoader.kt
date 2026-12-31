package app.clipseal.trials

import android.content.Context
import android.net.ConnectivityManager
import android.net.InetAddresses
import android.net.NetworkCapabilities
import android.os.SystemClock
import java.io.IOException
import java.net.InetAddress
import java.net.Proxy
import java.net.UnknownHostException
import java.util.Locale
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

private const val CAMERA_HOST = "camera.internal"
private const val CAMERA_URL = "http://$CAMERA_HOST:$PAGE_PORT"
private const val MOBILE_DATA_URL = "https://www.gstatic.com/generate_204"
private const val PAGE_PREVIEW_BYTES = 200L
private const val PIECE_BYTES = 64 * 1024
private val CAMERA_TIMEOUT = 30.seconds
private val LARGE_LOAD_LIMIT = 120.seconds

class PageLoader(context: Context, private val wifiLink: WifiLink, private val log: TrialLog) {
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)

    suspend fun loadPage(typedAddress: String): StepResult =
        loadFromCamera("Load page", "$CAMERA_URL/", typedAddress, Duration.ZERO) {
            "says \"${it.peekBody(PAGE_PREVIEW_BYTES).string().trim()}\", "
        }

    suspend fun load50Mb(typedAddress: String): StepResult =
        loadFromCamera("Load 50 MB", "$CAMERA_URL/50mb", typedAddress, LARGE_LOAD_LIMIT) { "" }

    suspend fun loadOverMobileData(): StepResult {
        log.add("Load over mobile data: default network is ${describeDefaultNetwork()}")
        return load("Load over mobile data", OkHttpClient(), MOBILE_DATA_URL) { "" }
    }

    private suspend fun loadFromCamera(
        action: String,
        url: String,
        typedAddress: String,
        wholeLimit: Duration,
        describeContent: (Response) -> String,
    ): StepResult {
        val joined = wifiLink.joined.value ?: return fail(action, "no Wi-Fi is joined")
        val address = try {
            if (typedAddress.isBlank()) joined.dhcpServer else InetAddresses.parseNumericAddress(typedAddress.trim())
        } catch (e: IllegalArgumentException) {
            return fail(action, describe(e))
        }
        if (address == null) return fail(action, "the network has no DHCP server and no address is typed")
        val client = OkHttpClient.Builder()
            .socketFactory(joined.network.socketFactory)
            .dns(CameraDns(address))
            .proxy(Proxy.NO_PROXY)
            .retryOnConnectionFailure(false)
            .connectTimeout(CAMERA_TIMEOUT)
            .readTimeout(CAMERA_TIMEOUT)
            .callTimeout(wholeLimit)
            .build()
        log.add("$action: asking ${address.hostAddress}")
        return load(action, client, url, describeContent)
    }

    private suspend fun load(
        action: String,
        client: OkHttpClient,
        url: String,
        describeContent: (Response) -> String,
    ): StepResult = withContext(Dispatchers.IO) {
        val start = SystemClock.elapsedRealtime()
        var bytes = 0L
        try {
            client.newCall(Request.Builder().url(url).build()).execute().use { response ->
                val content = describeContent(response)
                readPieces(response) { bytes += it }
                val milliseconds = SystemClock.elapsedRealtime() - start
                log.add("$action: HTTP ${response.code}, $content${describeSpeed(bytes, milliseconds)}")
                if (response.isSuccessful) StepResult.Ok else StepResult.Failed("HTTP ${response.code}")
            }
        } catch (e: IOException) {
            val duration = formatSeconds(SystemClock.elapsedRealtime() - start)
            fail(action, "${describe(e)} after $duration and $bytes bytes")
        } finally {
            client.connectionPool.evictAll()
        }
    }

    private fun fail(action: String, reason: String): StepResult {
        log.add("$action failed: $reason")
        return StepResult.Failed(reason)
    }

    private fun describeDefaultNetwork(): String {
        val capabilities = connectivity.getNetworkCapabilities(connectivity.activeNetwork) ?: return "missing"
        val transports = transportNames.filterKeys { capabilities.hasTransport(it) }.values.joinToString(" and ")
        val isValidated = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        return "$transports, ${if (isValidated) "validated" else "not validated"}"
    }
}

private val transportNames = mapOf(
    NetworkCapabilities.TRANSPORT_CELLULAR to "cellular",
    NetworkCapabilities.TRANSPORT_WIFI to "Wi-Fi",
    NetworkCapabilities.TRANSPORT_ETHERNET to "Ethernet",
    NetworkCapabilities.TRANSPORT_VPN to "VPN",
)

private class CameraDns(private val address: InetAddress) : Dns {
    override fun lookup(hostname: String): List<InetAddress> {
        if (hostname != CAMERA_HOST) throw UnknownHostException(hostname)
        return listOf(address)
    }
}

private fun readPieces(response: Response, onPiece: (Int) -> Unit) {
    val stream = response.body.byteStream()
    val piece = ByteArray(PIECE_BYTES)
    while (true) {
        val size = stream.read(piece)
        if (size < 0) return
        onPiece(size)
    }
}

private fun describeSpeed(bytes: Long, milliseconds: Long): String {
    val megabytesPerSecond = bytes / 1000.0 / milliseconds.coerceAtLeast(1)
    val speed = String.format(Locale.ROOT, "%.2f MB/s", megabytesPerSecond)
    return "$bytes bytes, ${formatSeconds(milliseconds)}, $speed"
}
