package app.flux.sync

import app.flux.sync.SyncCrypto.hex
import app.flux.sync.SyncCrypto.unhex
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/** The test values from SYNC-PLAN.md. NetPeek (CryptoKit) and Node.js give the same results. */
class SyncCryptoTest {
    private val secret = unhex("000102030405060708090a0b0c0d0e0f101112131415161718191a1b1c1d1e1f")
    private val phoneHello = """{"v":1,"mode":"sync","id":"phone-test","nonce":"AAAAAAAAAAAAAAAAAAAAAA=="}""".toByteArray()
    private val macHello = """{"v":1,"id":"mac-test","nonce":"AQEBAQEBAQEBAQEBAQEBAQ=="}""".toByteArray()

    @Test fun salt() {
        assertEquals("3077082114d1726c4d541bcd232cb7420c813d5eefe679cb56a3294cf552ee3e", hex(SyncCrypto.sha256(phoneHello, macHello)))
    }

    @Test fun sessionKeys() {
        val k = SyncCrypto.sessionKeys(secret, phoneHello, macHello)
        assertEquals("922c238fa246fd129a332b3db417517b5795859b7349c8ae9cf999cebef5c0cf", hex(k.phoneToMac))
        assertEquals("de4c3fa285f17c3355429afdc87002a23bcbd62750637f626c62d3619a5bc4db", hex(k.macToPhone))
    }

    @Test fun firstPhoneMessage() {
        val k = SyncCrypto.sessionKeys(secret, phoneHello, macHello)
        val sent = SyncCrypto.Channel(k.phoneToMac).seal("""{"t":"done"}""".toByteArray())
        assertEquals("8cfa36679f4c142df0dba32e46ce39a2064caef345ae9bdeae20c056", hex(sent))
        assertEquals("""{"t":"done"}""", String(SyncCrypto.Channel(k.phoneToMac).open(sent)))
    }

    @Test fun counterAdvancesAndTamperingFails() {
        val k = SyncCrypto.sessionKeys(secret, phoneHello, macHello)
        val tx = SyncCrypto.Channel(k.phoneToMac)
        val a = tx.seal("a".toByteArray())
        val b = tx.seal("a".toByteArray())
        assert(!a.contentEquals(b))
        val rx = SyncCrypto.Channel(k.phoneToMac)
        assertThrows(Exception::class.java) { rx.open(b) } // replayed out of order
        val bad = a.copyOf().also { it[0] = (it[0].toInt() xor 1).toByte() }
        assertThrows(Exception::class.java) { SyncCrypto.Channel(k.phoneToMac).open(bad) }
    }

    @Test fun mailbox() {
        assertEquals("gPNilvQ3DfwlSVyptZe9r7RK1g_d9l0BYLNWjyIDfJU", SyncCrypto.mailboxToken(secret))
        val phoneKey = SyncCrypto.phoneBoxKey(secret)
        assertEquals("1706f4fa66624a9fefc67f8b939d78ab9a5f01e32f9229a6543c7c690f755797", hex(phoneKey))
        assertEquals("3994b1d2594a438e37c6db505ac41e2190565b55175e29ad922b68718d38999c", hex(SyncCrypto.macBoxKey(secret)))
        val text = """{"v":1,"sent":1797784000000,"messages":[{"t":"state","have":0,"away":true}]}""".toByteArray()
        val box = SyncCrypto.sealBox(phoneKey, text, unhex("020202020202020202020202"))
        assertEquals(
            "02020202020202020202020253a07a110b20b3e551d1e6f7f8627ca18ef16cd49e0c6289be3d396c731401b5e49d4aa5d53af628c5337a44d88a806a34de8a3f69ce88a990466dc4bd0474c0bd2761a353185ce717ae76d809662681bd3b810464510b9baad1bad6",
            hex(box),
        )
        assertArrayEquals(text, SyncCrypto.openBox(phoneKey, box))
    }

    @Test fun base64Variants() {
        val bytes = SyncCrypto.randomBytes(32)
        assertArrayEquals(bytes, SyncCrypto.unb64(SyncCrypto.b64url(bytes)))
        assertArrayEquals(bytes, SyncCrypto.unb64(SyncCrypto.b64(bytes)))
    }
}
