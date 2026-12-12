package app.flux.data

import app.flux.data.db.SpeedTestDao
import app.flux.data.db.SpeedTestResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicLong

enum class TestPhase(val label: String) { Idle("Ready"), Ping("Ping"), Download("Download"), Upload("Upload"), Done("Done"), Failed("Couldn't finish") }

data class TestState(
    val phase: TestPhase = TestPhase.Idle,
    val liveMbps: Double = 0.0,
    val progress: Float = 0f,
    val pingMs: Int = 0,
    val jitterMs: Int = 0,
    val downMbps: Double = 0.0,
    val upMbps: Double = 0.0,
    val bytesUsed: Long = 0,
)

/**
 * Speed test against Cloudflare's public speed endpoints. Capped by time and bytes so it
 * uses roughly 20–80 MB depending on how fast the connection is.
 */
class SpeedTest(private val dao: SpeedTestDao, private val scope: CoroutineScope) {

    private val _state = MutableStateFlow(TestState())
    val state: StateFlow<TestState> = _state.asStateFlow()
    private var job: Job? = null

    val running: Boolean get() = job?.isActive == true

    fun start(networkLabel: String) {
        if (running) return
        job = scope.launch(Dispatchers.IO) {
            _state.value = TestState(phase = TestPhase.Ping)
            try {
                val (ping, jitter) = measurePing()
                _state.value = _state.value.copy(pingMs = ping, jitterMs = jitter, phase = TestPhase.Download, progress = 0f)
                val (down, downBytes) = measureDownload()
                _state.value = _state.value.copy(downMbps = down, phase = TestPhase.Upload, liveMbps = 0.0, progress = 0f, bytesUsed = downBytes)
                val (up, upBytes) = measureUpload()
                val total = downBytes + upBytes
                _state.value = _state.value.copy(upMbps = up, phase = TestPhase.Done, liveMbps = 0.0, progress = 1f, bytesUsed = total)
                dao.insert(SpeedTestResult(time = System.currentTimeMillis(), network = networkLabel, downMbps = down, upMbps = up, pingMs = ping, jitterMs = jitter, bytesUsed = total))
            } catch (t: Throwable) {
                _state.value = _state.value.copy(phase = TestPhase.Failed, liveMbps = 0.0)
            }
        }
    }

    fun cancel() {
        job?.cancel()
        _state.value = TestState()
    }

    fun reset() {
        if (!running) _state.value = TestState()
    }

    private fun open(url: String): HttpURLConnection = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 8_000
        readTimeout = 8_000
        useCaches = false
        setRequestProperty("User-Agent", "Flux-Android")
    }

    private suspend fun measurePing(): Pair<Int, Int> = withContext(Dispatchers.IO) {
        val times = ArrayList<Long>()
        repeat(8) {
            val t0 = System.nanoTime()
            val c = open("$BASE/__down?bytes=0")
            try {
                c.inputStream.use { it.readBytes() }
                times += (System.nanoTime() - t0) / 1_000_000
            } finally {
                c.disconnect()
            }
        }
        val sorted = times.drop(1).sorted() // first request includes the TLS handshake
        val ping = sorted.take((sorted.size + 1) / 2).average().toInt()
        val jitter = sorted.zipWithNext { a, b -> kotlin.math.abs(b - a) }.average().let { if (it.isNaN()) 0 else it.toInt() }
        ping to jitter
    }

    private suspend fun measureDownload(): Pair<Double, Long> = coroutineScope {
        val bytes = AtomicLong(0)
        val start = System.nanoTime()
        val deadline = start + DOWN_SECONDS * 1_000_000_000L
        val reporter = launch {
            while (isActive) {
                kotlinx.coroutines.delay(200)
                val elapsed = (System.nanoTime() - start) / 1e9
                _state.value = _state.value.copy(
                    liveMbps = bytes.get() * 8 / 1e6 / elapsed.coerceAtLeast(0.1),
                    progress = (elapsed / DOWN_SECONDS).toFloat().coerceIn(0f, 1f),
                )
            }
        }
        (0 until STREAMS).map {
            async(Dispatchers.IO) {
                val buf = ByteArray(64 * 1024)
                while (System.nanoTime() < deadline && bytes.get() < DOWN_CAP && isActive) {
                    val c = open("$BASE/__down?bytes=$CHUNK")
                    try {
                        c.inputStream.use { input ->
                            while (true) {
                                val n = input.read(buf)
                                if (n < 0) break
                                bytes.addAndGet(n.toLong())
                                if (System.nanoTime() >= deadline || bytes.get() >= DOWN_CAP) break
                            }
                        }
                    } finally {
                        c.disconnect()
                    }
                }
            }
        }.awaitAll()
        reporter.cancel()
        val elapsed = (System.nanoTime() - start) / 1e9
        (bytes.get() * 8 / 1e6 / elapsed) to bytes.get()
    }

    private suspend fun measureUpload(): Pair<Double, Long> = coroutineScope {
        val bytes = AtomicLong(0)
        val start = System.nanoTime()
        val deadline = start + UP_SECONDS * 1_000_000_000L
        val payload = ByteArray(256 * 1024) { (it % 251).toByte() }
        val reporter = launch {
            while (isActive) {
                kotlinx.coroutines.delay(200)
                val elapsed = (System.nanoTime() - start) / 1e9
                _state.value = _state.value.copy(
                    liveMbps = bytes.get() * 8 / 1e6 / elapsed.coerceAtLeast(0.1),
                    progress = (elapsed / UP_SECONDS).toFloat().coerceIn(0f, 1f),
                )
            }
        }
        (0 until 2).map {
            async(Dispatchers.IO) {
                while (System.nanoTime() < deadline && bytes.get() < UP_CAP && isActive) {
                    val c = open("$BASE/__up")
                    try {
                        c.requestMethod = "POST"
                        c.doOutput = true
                        c.setFixedLengthStreamingMode(payload.size * 8)
                        c.setRequestProperty("Content-Type", "application/octet-stream")
                        c.outputStream.use { out ->
                            repeat(8) {
                                out.write(payload)
                                bytes.addAndGet(payload.size.toLong())
                            }
                        }
                        c.responseCode
                    } finally {
                        c.disconnect()
                    }
                }
            }
        }.awaitAll()
        reporter.cancel()
        val elapsed = (System.nanoTime() - start) / 1e9
        (bytes.get() * 8 / 1e6 / elapsed) to bytes.get()
    }

    companion object {
        private const val BASE = "https://speed.cloudflare.com"
        private const val STREAMS = 4
        private const val CHUNK = 25_000_000
        private const val DOWN_SECONDS = 8
        private const val UP_SECONDS = 6
        private const val DOWN_CAP = 60L * 1024 * 1024
        private const val UP_CAP = 20L * 1024 * 1024
    }
}
