package app.flux.sync

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import org.json.JSONObject

/**
 * One direct connection to NetPeek ("The link" in SYNC-PLAN.md):
 * 4-byte big-endian length frames, a plain hello each way, then AES-256-GCM with counter nonces.
 */
class DirectLink private constructor(
    private val socket: Socket,
    private val input: DataInputStream,
    private val output: DataOutputStream,
    private val send: SyncCrypto.Channel,
    private val receive: SyncCrypto.Channel,
    val macId: String,
) : java.io.Closeable {

    fun sendJson(o: JSONObject) = writeFrame(output, send.seal(o.toString().toByteArray(Charsets.UTF_8)))

    /** Next message from the Mac. Throws (and the caller closes) if it doesn't decrypt. */
    fun receiveJson(): JSONObject = JSONObject(String(receive.open(readFrame(input)), Charsets.UTF_8))

    override fun close() {
        runCatching { socket.close() }
    }

    companion object {
        const val MAX_FRAME = 4 * 1024 * 1024
        private const val CONNECT_TIMEOUT_MS = 5_000
        private const val READ_TIMEOUT_MS = 10_000

        /**
         * Connects and runs the handshake. [mode] is "pair" (secret = QR secret) or "sync" (saved key).
         * [expectMacId], if set, must match the Mac's hello.
         */
        fun open(host: String, port: Int, mode: String, phoneId: String, secret: ByteArray, expectMacId: String?): DirectLink {
            val socket = Socket()
            try {
                socket.connect(InetSocketAddress(host, port), CONNECT_TIMEOUT_MS)
                socket.soTimeout = READ_TIMEOUT_MS
                socket.tcpNoDelay = true
                val input = DataInputStream(socket.getInputStream().buffered())
                val output = DataOutputStream(socket.getOutputStream().buffered())

                val phoneHello = JSONObject()
                    .put("v", 1).put("mode", mode).put("id", phoneId)
                    .put("nonce", SyncCrypto.b64(SyncCrypto.randomBytes(16)))
                    .toString().toByteArray(Charsets.UTF_8)
                writeFrame(output, phoneHello)
                val macHello = readFrame(input)
                val hello = JSONObject(String(macHello, Charsets.UTF_8))
                if (hello.optInt("v") != 1) throw IOException("Unsupported NetPeek version")
                val macId = hello.optString("id")
                if (expectMacId != null && macId != expectMacId) throw IOException("A different Mac answered")

                val keys = SyncCrypto.sessionKeys(secret, phoneHello, macHello)
                return DirectLink(
                    socket, input, output,
                    SyncCrypto.Channel(keys.phoneToMac), SyncCrypto.Channel(keys.macToPhone), macId,
                )
            } catch (t: Throwable) {
                runCatching { socket.close() }
                throw t
            }
        }

        private fun writeFrame(out: DataOutputStream, bytes: ByteArray) {
            if (bytes.size > MAX_FRAME) throw IOException("Message too large")
            out.writeInt(bytes.size)
            out.write(bytes)
            out.flush()
        }

        private fun readFrame(input: DataInputStream): ByteArray {
            val len = input.readInt()
            if (len < 0 || len > MAX_FRAME) throw IOException("Bad frame length")
            return ByteArray(len).also { input.readFully(it) }
        }
    }
}
