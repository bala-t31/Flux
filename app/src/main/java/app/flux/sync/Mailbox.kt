package app.flux.sync

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * The away-from-home mailbox: one locked box per device ("phone", "mac").
 * The service only ever sees encrypted bytes; see "Away from home" in SYNC-PLAN.md.
 */
class Mailbox(address: String, secret: ByteArray) {
    private val base = address.trimEnd('/')
    private val token = SyncCrypto.mailboxToken(secret)
    private val phoneKey = SyncCrypto.phoneBoxKey(secret)
    private val macKey = SyncCrypto.macBoxKey(secret)

    sealed interface Result {
        data object Ok : Result
        data object Empty : Result
        data object BadToken : Result
        data object TryLater : Result
        data class Failed(val code: Int) : Result
    }

    init {
        require(base.startsWith("https://") || base.startsWith("http://")) { "Mailbox address must be http(s)" }
    }

    /** Saves the phone's box (replaces the last one). */
    fun putPhone(plainJson: ByteArray): Result {
        val box = SyncCrypto.sealBox(phoneKey, plainJson)
        if (box.size > MAX_BOX) return Result.Failed(413)
        val c = open("$base/v1/phone", "PUT")
        return try {
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/octet-stream")
            c.setFixedLengthStreamingMode(box.size)
            c.outputStream.use { it.write(box) }
            classify(c.responseCode)
        } finally {
            c.disconnect()
        }
    }

    /** Reads and unlocks the Mac's box. Null with [Result.Empty] if there's nothing. */
    fun getMac(): Pair<Result, ByteArray?> {
        val c = open("$base/v1/mac", "GET")
        return try {
            when (val code = c.responseCode) {
                200 -> {
                    val bytes = c.inputStream.use { it.readBytes() }
                    if (bytes.size > MAX_BOX + 64) throw IOException("Box too large")
                    Result.Ok to SyncCrypto.openBox(macKey, bytes)
                }
                else -> classify(code) to null
            }
        } finally {
            c.disconnect()
        }
    }

    /** Empties both boxes. */
    fun deleteAll(): Result {
        val c = open("$base/v1", "DELETE")
        return try { classify(c.responseCode) } finally { c.disconnect() }
    }

    private fun open(url: String, method: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 10_000
            readTimeout = 15_000
            useCaches = false
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("User-Agent", "Flux-Android")
        }

    private fun classify(code: Int): Result = when {
        code == 200 || code == 204 -> Result.Ok
        code == 404 -> Result.Empty
        code == 401 -> Result.BadToken
        code == 429 || code >= 500 -> Result.TryLater
        else -> Result.Failed(code)
    }

    companion object {
        const val MAX_BOX = 1024 * 1024
        /** Stop adding usage to a box at about this size; the rest goes next time. */
        const val USAGE_BUDGET = 900_000
    }
}
