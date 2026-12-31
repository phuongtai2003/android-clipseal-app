package app.clipseal.trials

import android.os.SystemClock
import io.ktor.http.ContentType
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.ApplicationCallPipeline
import io.ktor.server.application.call
import io.ktor.server.cio.CIO
import io.ktor.server.engine.EmbeddedServer
import io.ktor.server.engine.embeddedServer
import io.ktor.server.plugins.origin
import io.ktor.server.request.httpMethod
import io.ktor.server.request.path
import io.ktor.server.response.respondBytesWriter
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import io.ktor.util.AttributeKey
import io.ktor.utils.io.writeFully
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

const val PAGE_PORT = 8080

private const val LARGE_LOAD_BYTES = 50_000_000L
private const val PIECE_BYTES = 64 * 1024
private const val STOP_GRACE_MILLIS = 500L
private const val STOP_LIMIT_MILLIS = 2_000L
private val sentBytesKey = AttributeKey<Long>("sentBytes")

class PageServer(private val scope: CoroutineScope, private val log: TrialLog, private val number: String) {
    private val oneAtATime = Dispatchers.IO.limitedParallelism(1)
    private var server: EmbeddedServer<*, *>? = null

    fun start() {
        scope.launch(oneAtATime) {
            if (server != null) {
                log.add("Page server is already started")
                return@launch
            }
            val created = createServer()
            try {
                created.start(wait = false)
                server = created
                log.add("Page server started on port $PAGE_PORT")
            } catch (e: IOException) {
                log.add("Page server did not start: ${describe(e)}")
            }
        }
    }

    fun stop() {
        scope.launch(oneAtATime) {
            server?.stop(STOP_GRACE_MILLIS, STOP_LIMIT_MILLIS)
            server = null
            log.add("Page server stopped")
        }
    }

    private fun createServer() = embeddedServer(CIO, port = PAGE_PORT, host = "0.0.0.0") {
        intercept(ApplicationCallPipeline.Monitoring) {
            val request = "${call.request.httpMethod.value} ${call.request.path()}"
            val start = SystemClock.elapsedRealtime()
            log.add("$request from ${call.request.origin.remoteAddress}")
            try {
                proceed()
            } finally {
                val sentBytes = call.attributes.getOrNull(sentBytesKey) ?: 0
                val duration = formatSeconds(SystemClock.elapsedRealtime() - start)
                log.add("$request ended with ${call.response.status()}, $sentBytes bytes, $duration")
            }
        }
        routing {
            get("/") { sendPage(call) }
            get("/50mb") { sendLargeLoad(call) }
        }
    }

    private suspend fun sendPage(call: ApplicationCall) {
        val page = "Clipseal trial $number\n"
        call.respondText(page)
        call.attributes.put(sentBytesKey, page.length.toLong())
    }

    private suspend fun sendLargeLoad(call: ApplicationCall) {
        val piece = ByteArray(PIECE_BYTES)
        call.respondBytesWriter(ContentType.Application.OctetStream, contentLength = LARGE_LOAD_BYTES) {
            var sent = 0L
            while (sent < LARGE_LOAD_BYTES) {
                val size = minOf(PIECE_BYTES.toLong(), LARGE_LOAD_BYTES - sent).toInt()
                writeFully(piece, 0, size)
                sent += size
                call.attributes.put(sentBytesKey, sent)
            }
        }
    }
}
