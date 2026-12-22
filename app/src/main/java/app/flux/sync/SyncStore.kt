package app.flux.sync

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** What the UI shows about the pairing. */
data class SyncStatus(
    val paired: Boolean = false,
    val macName: String = "",
    val lastSyncAt: Long = 0,
    val lastError: String? = null,
    val running: Boolean = false,
    val away: Boolean = true,
    val macAway: Boolean = true,
    val hasMailbox: Boolean = false,
)

/**
 * Pairing state in its own preferences file ("sync"), which is left out of Android Auto Backup
 * and of Flux's backup zip. The shared 32-byte key is stored encrypted with an Android Keystore key,
 * so a copied preferences file is useless on another phone.
 */
class SyncStore(context: Context) {
    private val prefs = context.getSharedPreferences("sync", Context.MODE_PRIVATE)

    private val _status = MutableStateFlow(readStatus())
    val status: StateFlow<SyncStatus> = _status.asStateFlow()

    val phoneId: String
        get() = prefs.getString(K_PHONE_ID, null) ?: UUID.randomUUID().toString().also {
            prefs.edit().putString(K_PHONE_ID, it).apply()
        }

    val paired: Boolean get() = prefs.contains(K_KEY) && prefs.getString(K_MAC_ID, null) != null
    val macId: String? get() = prefs.getString(K_MAC_ID, null)
    val macName: String get() = prefs.getString(K_MAC_NAME, "") ?: ""
    val mailbox: String? get() = prefs.getString(K_MAILBOX, null)?.takeIf { it.isNotBlank() }
    val port: Int get() = prefs.getInt(K_PORT, DEFAULT_PORT)
    val qrHosts: List<String> get() = prefs.getString(K_HOSTS, "").orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }
    val lastAddress: String? get() = prefs.getString(K_LAST_ADDRESS, null)
    val away: Boolean get() = prefs.getBoolean(K_AWAY, true)
    val macAway: Boolean get() = prefs.getBoolean(K_MAC_AWAY, true)
    /** End of the newest range saved from the Mac (our "have"). */
    val macHave: Long get() = prefs.getLong(K_MAC_HAVE, 0)
    /** The Mac's latest "have": how far it has the phone's data. */
    val macHasPhoneUntil: Long get() = prefs.getLong(K_MAC_HAS, 0)
    val lastMacBoxSent: Long get() = prefs.getLong(K_LAST_MAC_SENT, 0)
    val lastDirectOk: Long get() = prefs.getLong(K_LAST_DIRECT, 0)
    val lastMailboxAt: Long get() = prefs.getLong(K_LAST_MAILBOX, 0)

    fun key(): ByteArray? {
        val enc = prefs.getString(K_KEY, null) ?: return null
        return runCatching { decrypt(SyncCrypto.unb64(enc)) }.getOrNull()
    }

    fun savePairing(macId: String, macName: String, key: ByteArray, mailbox: String?, port: Int, hosts: List<String>) {
        prefs.edit()
            .putString(K_MAC_ID, macId)
            .putString(K_MAC_NAME, macName)
            .putString(K_KEY, SyncCrypto.b64(encrypt(key)))
            .putString(K_MAILBOX, mailbox ?: "")
            .putInt(K_PORT, port)
            .putString(K_HOSTS, hosts.joinToString(","))
            .putLong(K_MAC_HAVE, 0)
            .putLong(K_MAC_HAS, 0)
            .putLong(K_LAST_MAC_SENT, 0)
            .putLong(K_LAST_SENT, 0)
            .putBoolean(K_MAC_AWAY, true)
            .remove(K_ERROR)
            .apply()
        refresh()
    }

    fun clearPairing() {
        val id = phoneId
        val away = away
        prefs.edit().clear().putString(K_PHONE_ID, id).putBoolean(K_AWAY, away).apply()
        refresh()
    }

    fun setAway(on: Boolean) { prefs.edit().putBoolean(K_AWAY, on).apply(); refresh() }
    fun setMacAway(on: Boolean) { prefs.edit().putBoolean(K_MAC_AWAY, on).apply(); refresh() }
    fun setMacHave(v: Long) { prefs.edit().putLong(K_MAC_HAVE, v).apply() }
    fun setMacHasPhoneUntil(v: Long) { prefs.edit().putLong(K_MAC_HAS, v).apply() }
    fun setLastMacBoxSent(v: Long) { prefs.edit().putLong(K_LAST_MAC_SENT, v).apply() }
    fun setLastAddress(v: String) { prefs.edit().putString(K_LAST_ADDRESS, v).apply() }
    fun setLastMailboxAt(v: Long) { prefs.edit().putLong(K_LAST_MAILBOX, v).apply() }

    /** A box "sent" time that is always higher than the last one. */
    fun nextBoxSent(now: Long): Long {
        val v = maxOf(now, prefs.getLong(K_LAST_SENT, 0) + 1)
        prefs.edit().putLong(K_LAST_SENT, v).apply()
        return v
    }

    fun markSynced(direct: Boolean, now: Long) {
        val e = prefs.edit().putLong(K_LAST_SYNC, now).remove(K_ERROR)
        if (direct) e.putLong(K_LAST_DIRECT, now)
        e.apply()
        refresh()
    }

    fun markError(message: String) { prefs.edit().putString(K_ERROR, message).apply(); refresh() }

    fun setRunning(running: Boolean) { _status.value = _status.value.copy(running = running) }

    fun refresh() { _status.value = readStatus().copy(running = _status.value.running) }

    private fun readStatus() = SyncStatus(
        paired = prefs.contains(K_KEY) && prefs.getString(K_MAC_ID, null) != null,
        macName = prefs.getString(K_MAC_NAME, "") ?: "",
        lastSyncAt = prefs.getLong(K_LAST_SYNC, 0),
        lastError = prefs.getString(K_ERROR, null),
        away = prefs.getBoolean(K_AWAY, true),
        macAway = prefs.getBoolean(K_MAC_AWAY, true),
        hasMailbox = !prefs.getString(K_MAILBOX, null).isNullOrBlank(),
    )

    // ---- Android Keystore wrapping of the shared key ----

    private fun keystoreKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }

    private fun encrypt(plain: ByteArray): ByteArray {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, keystoreKey())
        return c.iv + c.doFinal(plain)
    }

    private fun decrypt(data: ByteArray): ByteArray {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, keystoreKey(), GCMParameterSpec(128, data.copyOfRange(0, 12)))
        return c.doFinal(data.copyOfRange(12, data.size))
    }

    companion object {
        const val DEFAULT_PORT = 48210
        private const val ALIAS = "flux_sync_key"
        private const val K_PHONE_ID = "phoneId"
        private const val K_MAC_ID = "macId"
        private const val K_MAC_NAME = "macName"
        private const val K_KEY = "key"
        private const val K_MAILBOX = "mailbox"
        private const val K_PORT = "port"
        private const val K_HOSTS = "hosts"
        private const val K_LAST_ADDRESS = "lastAddress"
        private const val K_AWAY = "away"
        private const val K_MAC_AWAY = "macAway"
        private const val K_MAC_HAVE = "macHave"
        private const val K_MAC_HAS = "macHasPhoneUntil"
        private const val K_LAST_MAC_SENT = "lastMacBoxSent"
        private const val K_LAST_SENT = "lastSent"
        private const val K_LAST_DIRECT = "lastDirectOk"
        private const val K_LAST_MAILBOX = "lastMailboxAt"
        private const val K_LAST_SYNC = "lastSyncAt"
        private const val K_ERROR = "lastError"
    }
}
