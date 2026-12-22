package app.flux.sync

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * The encryption from SYNC-PLAN.md ("The link" and "Away from home"), shared with NetPeek.
 * Pure JVM code (no Android APIs) so the plan's test values run as unit tests.
 */
object SyncCrypto {
    const val INFO_PHONE_TO_MAC = "netpeek-flux/1 phone-to-mac"
    const val INFO_MAC_TO_PHONE = "netpeek-flux/1 mac-to-phone"
    const val INFO_MAILBOX_TOKEN = "netpeek-flux/1 mailbox-token"
    const val INFO_MAILBOX_PHONE = "netpeek-flux/1 mailbox phone"
    const val INFO_MAILBOX_MAC = "netpeek-flux/1 mailbox mac"

    private val random = SecureRandom()

    fun randomBytes(n: Int): ByteArray = ByteArray(n).also { random.nextBytes(it) }

    fun sha256(vararg parts: ByteArray): ByteArray {
        val md = MessageDigest.getInstance("SHA-256")
        parts.forEach { md.update(it) }
        return md.digest()
    }

    private fun hmac(key: ByteArray, data: ByteArray): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key, "HmacSHA256"))
        return mac.doFinal(data)
    }

    /** HKDF-SHA256 (RFC 5869). An empty salt means 32 zero bytes, as the RFC says. */
    fun hkdf(secret: ByteArray, salt: ByteArray, info: String, length: Int = 32): ByteArray {
        val prk = hmac(if (salt.isEmpty()) ByteArray(32) else salt, secret)
        val out = java.io.ByteArrayOutputStream()
        var t = ByteArray(0)
        var counter = 1
        while (out.size() < length) {
            t = hmac(prk, t + info.toByteArray(Charsets.UTF_8) + byteArrayOf(counter.toByte()))
            out.write(t)
            counter++
        }
        return out.toByteArray().copyOf(length)
    }

    /** Keys for one direct connection, from both hello messages exactly as sent. */
    data class SessionKeys(val phoneToMac: ByteArray, val macToPhone: ByteArray)

    fun sessionKeys(secret: ByteArray, phoneHello: ByteArray, macHello: ByteArray): SessionKeys {
        val salt = sha256(phoneHello, macHello)
        return SessionKeys(hkdf(secret, salt, INFO_PHONE_TO_MAC), hkdf(secret, salt, INFO_MAC_TO_PHONE))
    }

    fun gcmEncrypt(key: ByteArray, nonce: ByteArray, plain: ByteArray): ByteArray {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))
        return c.doFinal(plain) // ciphertext followed by the 16-byte tag
    }

    /** Throws if the key is wrong or the data was changed. */
    fun gcmDecrypt(key: ByteArray, nonce: ByteArray, sealed: ByteArray): ByteArray {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))
        return c.doFinal(sealed)
    }

    /** Four zero bytes, then the 8-byte big-endian message counter. */
    fun counterNonce(counter: Long): ByteArray {
        val n = ByteArray(12)
        for (i in 0 until 8) n[4 + i] = (counter ushr (56 - 8 * i)).toByte()
        return n
    }

    /** One direction of a direct connection: counts messages from 0. */
    class Channel(private val key: ByteArray) {
        private var counter = 0L
        fun seal(plain: ByteArray): ByteArray = gcmEncrypt(key, counterNonce(counter++), plain)
        fun open(sealed: ByteArray): ByteArray = gcmDecrypt(key, counterNonce(counter++), sealed)
    }

    // ---- Mailbox ----

    fun mailboxToken(key: ByteArray): String = b64url(hkdf(key, ByteArray(0), INFO_MAILBOX_TOKEN))
    fun phoneBoxKey(key: ByteArray): ByteArray = hkdf(key, ByteArray(0), INFO_MAILBOX_PHONE)
    fun macBoxKey(key: ByteArray): ByteArray = hkdf(key, ByteArray(0), INFO_MAILBOX_MAC)

    /** 12-byte random nonce, then ciphertext and tag. */
    fun sealBox(boxKey: ByteArray, plain: ByteArray, nonce: ByteArray = randomBytes(12)): ByteArray =
        nonce + gcmEncrypt(boxKey, nonce, plain)

    fun openBox(boxKey: ByteArray, box: ByteArray): ByteArray {
        require(box.size > 12 + 16) { "box too short" }
        return gcmDecrypt(boxKey, box.copyOfRange(0, 12), box.copyOfRange(12, box.size))
    }

    // ---- Encodings ----

    fun b64(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)
    fun b64url(bytes: ByteArray): String = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)

    /** Accepts standard or URL-safe base64, with or without padding. */
    fun unb64(text: String): ByteArray {
        val clean = text.trim().replace('-', '+').replace('_', '/')
        val padded = clean + "=".repeat((4 - clean.length % 4) % 4)
        return Base64.getDecoder().decode(padded)
    }

    fun hex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it) }
    fun unhex(text: String): ByteArray = ByteArray(text.length / 2) { text.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
}
