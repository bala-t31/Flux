package app.flux.sync

import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.Settings
import app.flux.data.Link
import app.flux.util.Time
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** What a scanned NetPeek QR code says. */
data class PairCode(
    val macId: String,
    val secret: ByteArray,
    val port: Int,
    val hosts: List<String>,
    val mailbox: String?,
)

sealed interface PairResult {
    data class Paired(val macName: String) : PairResult
    data class Failed(val message: String) : PairResult
}

/**
 * Syncs Flux with NetPeek on a Mac, following SYNC-PLAN.md version 1.
 * On Wi-Fi it talks to the Mac directly; anywhere else it uses the encrypted mailbox
 * (if both apps allow "Sync when away from home").
 */
class SyncManager(
    private val context: Context,
    private val store: SyncStore,
    private val messages: SyncMessages,
    private val link: () -> Link,
) {
    private val finder = MacFinder(context)
    private val mutex = Mutex()
    @Volatile private var lastMailboxUserRead = 0L

    val status: StateFlow<SyncStatus> = store.status

    // ---------- Pairing ----------

    fun parseCode(text: String): PairCode? = runCatching {
        val uri = Uri.parse(text.trim())
        if (uri.scheme != "netpeek" || uri.host != "pair") return null
        if (uri.getQueryParameter("v") != "1") return null
        val id = uri.getQueryParameter("id")?.takeIf { it.isNotBlank() } ?: return null
        val secret = SyncCrypto.unb64(uri.getQueryParameter("s") ?: return null)
        if (secret.size != 32) return null
        val port = uri.getQueryParameter("p")?.toIntOrNull() ?: SyncStore.DEFAULT_PORT
        val hosts = uri.getQueryParameter("h").orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }
        val mailbox = uri.getQueryParameter("m")?.takeIf { it.startsWith("https://") || it.startsWith("http://") }
        PairCode(id, secret, port, hosts, mailbox)
    }.getOrNull()

    suspend fun pair(code: PairCode, onProgress: (String) -> Unit = {}): PairResult = withContext(Dispatchers.IO) {
        mutex.withLock {
            onProgress("Looking for your Mac…")
            val candidates = LinkedHashSet<Pair<String, Int>>()
            code.hosts.forEach { candidates += it to code.port }
            for ((host, port) in candidates) {
                val r = runCatching { pairDirect(host, port, code) }.getOrNull()
                if (r != null) return@withContext r
            }
            finder.find(code.macId)?.let { (host, port) ->
                runCatching { pairDirect(host, port, code) }.getOrNull()?.let { return@withContext it }
            }
            val mailbox = code.mailbox
                ?: return@withContext PairResult.Failed("Couldn't reach your Mac. Make sure both are on the same Wi-Fi and NetPeek is showing the code.")
            onProgress("Pairing through the mailbox…")
            pairViaMailbox(code, mailbox)
        }
    }

    private fun pairDirect(host: String, port: Int, code: PairCode): PairResult {
        DirectLink.open(host, port, "pair", store.phoneId, code.secret, code.macId).use { l ->
            l.sendJson(JSONObject().put("t", "pair").put("id", store.phoneId).put("name", phoneName()))
            val reply = l.receiveJson()
            if (reply.optString("t") != "paired") return PairResult.Failed("Your Mac didn't accept the pairing.")
            val key = SyncCrypto.unb64(reply.getString("key"))
            require(key.size == 32) { "bad key" }
            val name = reply.optString("name").ifBlank { "Mac" }
            val mailbox = reply.optString("mailbox").takeIf { it.startsWith("http") } ?: code.mailbox
            store.savePairing(code.macId, name, key, mailbox, port, code.hosts)
            store.setLastAddress("$host:$port")
            l.sendJson(JSONObject().put("t", "ok"))
            store.markSynced(direct = true, now = Time.now())
            return PairResult.Paired(name)
        }
    }

    private suspend fun pairViaMailbox(code: PairCode, address: String): PairResult {
        val mb = Mailbox(address, code.secret)
        val box = JSONObject().put("v", 1).put("sent", Time.now())
            .put("messages", JSONArray().put(JSONObject().put("t", "pair").put("id", store.phoneId).put("name", phoneName())))
        if (mb.putPhone(box.toString().toByteArray()) != Mailbox.Result.Ok) {
            return PairResult.Failed("Couldn't reach your Mac or the mailbox. Check your internet connection.")
        }
        val deadline = Time.now() + 2 * 60_000L
        while (Time.now() < deadline) {
            delay(3_000)
            val (_, bytes) = runCatching { mb.getMac() }.getOrDefault(Mailbox.Result.TryLater to null)
            if (bytes == null) continue
            val msgs = runCatching { JSONObject(String(bytes)).optJSONArray("messages") }.getOrNull() ?: continue
            for (i in 0 until msgs.length()) {
                val m = msgs.optJSONObject(i) ?: continue
                if (m.optString("t") != "paired") continue
                val key = SyncCrypto.unb64(m.getString("key"))
                if (key.size != 32) continue
                val name = m.optString("name").ifBlank { "Mac" }
                val mailbox = m.optString("mailbox").takeIf { it.startsWith("http") } ?: address
                store.savePairing(code.macId, name, key, mailbox, code.port, code.hosts)
                runCatching { mb.deleteAll() } // empties the boxes made with the one-time QR secret
                store.markSynced(direct = false, now = Time.now())
                return PairResult.Paired(name)
            }
        }
        return PairResult.Failed("Your Mac didn't answer in time. Try again while the code is on screen.")
    }

    // ---------- Syncing ----------

    /** Background sync, right after Flux saves new usage (called from FluxService). */
    suspend fun runScheduled() = run(userOpened = false)

    /** When someone opens the Mac page or taps "Sync now". */
    suspend fun syncNow() = run(userOpened = true)

    private suspend fun run(userOpened: Boolean) = withContext(Dispatchers.IO) {
        if (!store.paired) return@withContext
        if (!mutex.tryLock()) return@withContext
        store.setRunning(true)
        try {
            val key = store.key() ?: run { store.markError("Pairing key is missing. Pair again."); return@withContext }
            val now = Time.now()
            var directOk = false
            if (link() == Link.Wifi) {
                directOk = runCatching { syncDirect(key) }.getOrDefault(false)
                if (directOk) store.markSynced(direct = true, now = Time.now())
            }
            if (directOk) return@withContext

            val mailbox = store.mailbox
            val awayAllowed = store.away && store.macAway && mailbox != null && link() != Link.None
            val recentDirect = now - store.lastDirectOk < 15 * 60_000L
            val due = if (userOpened) now - lastMailboxUserRead >= 60_000L else now - store.lastMailboxAt >= 30 * 60_000L
            if (awayAllowed && !recentDirect && due && mailbox != null) {
                if (userOpened) lastMailboxUserRead = now
                store.setLastMailboxAt(now)
                when (runCatching { syncMailbox(mailbox, key) }.getOrElse { MailboxOutcome.Failed }) {
                    MailboxOutcome.Ok -> store.markSynced(direct = false, now = Time.now())
                    MailboxOutcome.BadToken -> store.markError("The mailbox didn't accept this phone. Try pairing again.")
                    MailboxOutcome.Failed -> store.markError("Couldn't reach your Mac")
                    MailboxOutcome.Later -> Unit
                }
            } else if (link() == Link.Wifi && !recentDirect) {
                store.markError("Couldn't reach your Mac")
            }
        } finally {
            store.setRunning(false)
            mutex.unlock()
        }
    }

    /** Last address that worked, then Bonjour, then the addresses from the QR code. */
    private suspend fun syncDirect(key: ByteArray): Boolean {
        val macId = store.macId ?: return false
        val tried = HashSet<String>()
        suspend fun attempt(host: String, port: Int): Boolean {
            if (!tried.add("$host:$port")) return false
            return runCatching { syncOver(host, port, key, macId) }.getOrDefault(false).also {
                if (it) store.setLastAddress("$host:$port")
            }
        }
        store.lastAddress?.let { a ->
            val host = a.substringBeforeLast(':')
            val port = a.substringAfterLast(':').toIntOrNull()
            if (port != null && attempt(host, port)) return true
        }
        finder.find(macId)?.let { (host, port) -> if (attempt(host, port)) return true }
        for (h in store.qrHosts) if (attempt(h, store.port)) return true
        return false
    }

    private suspend fun syncOver(host: String, port: Int, key: ByteArray, macId: String): Boolean {
        DirectLink.open(host, port, "sync", store.phoneId, key, macId).use { l ->
            l.sendJson(stateMessage())
            val macState = l.receiveJson()
            if (macState.optString("t") != "state") return false
            handleState(macState)

            val start = messages.sendStart(store.macHasPhoneUntil)
            for (m in messages.usageMessages(start)) l.sendJson(m)
            l.sendJson(messages.planMessage())
            l.sendJson(JSONObject().put("t", "done"))

            while (true) {
                val m = l.receiveJson()
                when (m.optString("t")) {
                    "usage" -> store.setMacHave(maxOf(store.macHave, messages.applyUsage(m)))
                    "done" -> break
                    else -> Unit // unknown messages are ignored, so either app can add things later
                }
            }
            l.sendJson(JSONObject().put("t", "ok"))
            return true
        }
    }

    private enum class MailboxOutcome { Ok, BadToken, Failed, Later }

    /** Read the Mac's box, then save ours. */
    private suspend fun syncMailbox(address: String, key: ByteArray): MailboxOutcome {
        val mb = Mailbox(address, key)
        val (readResult, bytes) = mb.getMac()
        when (readResult) {
            Mailbox.Result.BadToken -> return MailboxOutcome.BadToken
            Mailbox.Result.TryLater -> return MailboxOutcome.Later
            is Mailbox.Result.Failed -> return MailboxOutcome.Failed
            else -> Unit
        }
        if (bytes != null) {
            val box = JSONObject(String(bytes, Charsets.UTF_8))
            val sent = box.optLong("sent")
            if (sent > store.lastMacBoxSent) {
                val msgs = box.optJSONArray("messages") ?: JSONArray()
                for (i in 0 until msgs.length()) {
                    val m = msgs.optJSONObject(i) ?: continue
                    when (m.optString("t")) {
                        "state" -> handleState(m)
                        "usage" -> store.setMacHave(maxOf(store.macHave, messages.applyUsage(m)))
                    }
                }
                store.setLastMacBoxSent(sent)
            }
        }
        if (!store.macAway) return MailboxOutcome.Ok // the Mac turned away sync off: don't upload

        val out = JSONArray().put(stateMessage())
        var size = 200
        for (m in messages.usageMessages(messages.sendStart(store.macHasPhoneUntil))) {
            val len = m.toString().length
            if (size + len > Mailbox.USAGE_BUDGET) break
            out.put(m)
            size += len
        }
        out.put(messages.planMessage())
        val box = JSONObject().put("v", 1).put("sent", store.nextBoxSent(Time.now())).put("messages", out)
        return when (mb.putPhone(box.toString().toByteArray(Charsets.UTF_8))) {
            Mailbox.Result.Ok -> MailboxOutcome.Ok
            Mailbox.Result.BadToken -> MailboxOutcome.BadToken
            Mailbox.Result.TryLater -> MailboxOutcome.Later
            else -> MailboxOutcome.Failed
        }
    }

    private fun stateMessage() = JSONObject().put("t", "state").put("have", store.macHave).put("away", store.away)

    private fun handleState(m: JSONObject) {
        store.setMacHasPhoneUntil(m.optLong("have", 0))
        store.setMacAway(if (m.has("away")) m.optBoolean("away", true) else true)
    }

    // ---------- Settings ----------

    /** "Sync when away from home". Turning it off empties the mailbox, which stops it for both apps. */
    suspend fun setAway(on: Boolean) = withContext(Dispatchers.IO) {
        store.setAway(on)
        if (!on) deleteMailbox()
    }

    suspend fun unpair(keepHistory: Boolean) = withContext(Dispatchers.IO) {
        mutex.withLock {
            deleteMailbox()
            store.clearPairing()
            if (!keepHistory) messages.clearMacData()
        }
    }

    private fun deleteMailbox() {
        val address = store.mailbox ?: return
        val key = store.key() ?: return
        runCatching { Mailbox(address, key).deleteAll() }
    }

    private fun phoneName(): String =
        runCatching { Settings.Global.getString(context.contentResolver, Settings.Global.DEVICE_NAME) }.getOrNull()
            ?.takeIf { it.isNotBlank() } ?: "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}"
}
