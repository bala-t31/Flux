package app.flux.data

import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.TrafficStats
import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class Link(val label: String) { None("Offline"), Mobile("Mobile data"), Wifi("Wi-Fi"), Other("Connected") }

data class Speed(val down: Long, val up: Long, val link: Link, val at: Long) {
    val total: Long get() = down + up
}

/**
 * Live network speed from the kernel's byte counters (TrafficStats), sampled about once a
 * second. Safe to call from several places: rates are computed from elapsed time.
 */
class LiveMeter(private val connectivity: ConnectivityManager) {

    private var lastRx = -1L
    private var lastTx = -1L
    private var lastMobile = -1L
    private var lastAt = 0L

    private val _speed = MutableStateFlow(Speed(0, 0, Link.None, 0))
    val speed: StateFlow<Speed> = _speed.asStateFlow()

    private val _history = MutableStateFlow<List<Speed>>(emptyList())
    /** The last 90 samples, for the live chart. */
    val history: StateFlow<List<Speed>> = _history.asStateFlow()

    /** Bytes moved since the app/service started measuring, split by network. */
    private val _sessionBytes = MutableStateFlow(0L to 0L)
    val sessionBytes: StateFlow<Pair<Long, Long>> = _sessionBytes.asStateFlow()

    /** Wi-Fi bytes since last call to [takeWifiDelta], for per-network-name tracking. */
    private var wifiAccumulator = 0L

    @Synchronized
    fun sample(): Speed {
        val now = SystemClock.elapsedRealtime()
        val rx = TrafficStats.getTotalRxBytes()
        val tx = TrafficStats.getTotalTxBytes()
        val mobile = TrafficStats.getMobileRxBytes() + TrafficStats.getMobileTxBytes()
        val link = link()
        if (rx < 0 || tx < 0) return _speed.value

        val elapsed = now - lastAt
        if (lastAt == 0L || elapsed > 30_000L || rx < lastRx || tx < lastTx) {
            lastRx = rx; lastTx = tx; lastMobile = mobile; lastAt = now
            return _speed.value
        }
        if (elapsed < 400L) return _speed.value

        val dRx = rx - lastRx
        val dTx = tx - lastTx
        val dMobile = (mobile - lastMobile).coerceAtLeast(0)
        val dOther = (dRx + dTx - dMobile).coerceAtLeast(0)
        lastRx = rx; lastTx = tx; lastMobile = mobile; lastAt = now

        val s = Speed(dRx * 1000 / elapsed, dTx * 1000 / elapsed, link, System.currentTimeMillis())
        _speed.value = s
        _history.value = (_history.value + s).takeLast(90)
        val (m, w) = _sessionBytes.value
        _sessionBytes.value = (m + dMobile) to (w + dOther)
        if (link == Link.Wifi) wifiAccumulator += dOther
        return s
    }

    @Synchronized
    fun takeWifiDelta(): Long {
        val v = wifiAccumulator
        wifiAccumulator = 0
        return v
    }

    fun link(): Link {
        val caps = runCatching { connectivity.getNetworkCapabilities(connectivity.activeNetwork) }.getOrNull()
            ?: return Link.None
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> Link.Wifi
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> Link.Mobile
            else -> Link.Other
        }
    }
}
