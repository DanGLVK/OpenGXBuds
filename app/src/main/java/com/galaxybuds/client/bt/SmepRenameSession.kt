package com.galaxybuds.client.bt

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.os.SystemClock
import com.galaxybuds.client.GalaxyBudsClientApp
import com.galaxybuds.client.core.MsgId
import com.galaxybuds.client.core.Models
import com.galaxybuds.client.core.SmepProtocol
import com.galaxybuds.client.core.SppMessage
import com.galaxybuds.client.core.Uuids
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.Closeable
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.UUID

/**
 * Temporary SMEP ("alternative") connection used while renaming.
 *
 * Only one SMEP session may exist at a time. While [isActive] is true, the
 * normal SPP connection and background reconnect logic stand down so they
 * cannot steal the RFCOMM channel mid-operation. [close] always clears the
 * flag, and the caller restores the regular connection afterwards.
 */
class SmepRenameSession private constructor(
    private val socket: BluetoothSocket,
    private val model: Models,
) : Closeable {
    private val input = socket.inputStream
    private val output = socket.outputStream
    private var rx = ByteArray(0)

    suspend fun readRenameInfo(timeoutMs: Long = 6_000): SmepProtocol.RenameInfo =
        withContext(Dispatchers.IO) {
            val features = readProperty(SmepProtocol.SUPPORTED_FEATURES, timeoutMs)
            val states = readProperty(SmepProtocol.ALL_CURRENT_STATES, timeoutMs)
            SmepProtocol.renameInfoFrom(features, states)
                ?: throw IOException("Earbuds did not expose rename capability")
        }

    suspend fun writeRename(name: String, unixSeconds: Long, timeoutMs: Long = 8_000) {
        withContext(Dispatchers.IO) {
            output.write(SmepProtocol.renameFrame(name, unixSeconds, model))
            output.flush()
            val deadline = SystemClock.elapsedRealtime() + timeoutMs
            readUntil(deadline) { SmepProtocol.isRenameAck(it) }
        }
    }

    private fun readProperty(property: Int, timeoutMs: Long): Pair<Int, List<SmepProtocol.Property>> {
        output.write(SmepProtocol.readPropertyFrame(property, model))
        output.flush()
        val deadline = SystemClock.elapsedRealtime() + timeoutMs
        val message = readUntil(deadline) { alt ->
            if (alt.id != MsgId.READ_PROPERTY.v || alt.payload.size < 2) return@readUntil false
            val type = (alt.payload[0].toInt() and 0xFF) or
                ((alt.payload[1].toInt() and 0xFF) shl 8)
            type == property
        }
        return SmepProtocol.decodeReadProperty(message) ?: throw IOException("Malformed SMEP property response")
    }

    private fun readUntil(deadline: Long, accept: (SmepProtocol.AltMessage) -> Boolean): SmepProtocol.AltMessage {
        while (true) {
            drainMessages().firstOrNull(accept)?.let { return it }
            val remaining = deadline - SystemClock.elapsedRealtime()
            if (remaining <= 0) throw SocketTimeoutException("SMEP response timed out")
            val available = try {
                input.available()
            } catch (e: IOException) {
                throw IOException("SMEP read failed: ${e.message}", e)
            }
            if (available <= 0) {
                Thread.sleep(20)
                continue
            }
            val buf = ByteArray(available.coerceAtMost(2048))
            val read = try {
                input.read(buf)
            } catch (e: IOException) {
                throw IOException("SMEP read failed: ${e.message}", e)
            }
            if (read < 0) throw IOException("SMEP connection closed")
            if (read == 0) continue
            val merged = ByteArray(rx.size + read)
            System.arraycopy(rx, 0, merged, 0, rx.size)
            System.arraycopy(buf, 0, merged, rx.size, read)
            rx = merged
            drainMessages().firstOrNull(accept)?.let { return it }
        }
    }

    private fun drainMessages(): List<SmepProtocol.AltMessage> {
        if (rx.size < 6) return emptyList()
        val chunk = SppMessage.decodeRawChunk(rx, rx.size, model, alternative = true)
        if (chunk.bytesConsumed > 0) {
            rx = rx.copyOfRange(chunk.bytesConsumed, rx.size)
        }
        return chunk.messages.mapNotNull(SmepProtocol::unwrap)
    }

    override fun close() {
        runCatching { socket.close() }
        isActive = false
    }

    companion object {
        @Volatile
        var isActive: Boolean = false
            private set

        @Volatile
        private var pendingSocket: BluetoothSocket? = null

        /** Releases the gate and aborts any in-flight connect socket. */
        fun abortPending() {
            isActive = false
            val closing = pendingSocket
            pendingSocket = null
            runCatching { closing?.close() }
        }

        private const val CONNECT_ATTEMPTS = 3
        private const val CONNECT_RETRY_DELAY_MS = 1_000L
        private const val CONNECT_TIMEOUT_MS = 10_000L

        /**
         * Opens the SMEP channel. [beforeConnect] must tear down the normal
         * SPP session first; the flag stays set across that teardown so no
         * automatic reconnect can race us.
         */
        suspend fun open(
            address: String,
            model: Models,
            beforeConnect: suspend () -> Unit,
        ): SmepRenameSession {
            isActive = true
            try {
                beforeConnect()
                delay(350)
                val device = remoteDevice(address)
                var lastError: Exception? = null
                repeat(CONNECT_ATTEMPTS) { attempt ->
                    val socket = try {
                        connectSocket(device)
                    } catch (e: Exception) {
                        lastError = e
                        null
                    }
                    if (socket != null) {
                        if (!isActive) {
                            runCatching { socket.close() }
                            throw kotlinx.coroutines.CancellationException("Rename cancelled")
                        }
                        return SmepRenameSession(socket, model)
                    }
                    if (attempt + 1 < CONNECT_ATTEMPTS) delay(CONNECT_RETRY_DELAY_MS)
                }
                throw lastError ?: IOException("Could not open SMEP channel")
            } catch (e: Exception) {
                isActive = false
                throw e
            }
        }

        private fun remoteDevice(address: String): android.bluetooth.BluetoothDevice {
            val manager = GalaxyBudsClientApp.appContext
                .getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            val adapter: BluetoothAdapter? = manager?.adapter
            return adapter?.getRemoteDevice(address)
                ?: throw IOException("Bluetooth adapter unavailable")
        }

        private suspend fun connectSocket(device: android.bluetooth.BluetoothDevice): BluetoothSocket {
            val uuid = UUID.fromString(Uuids.SMEP_SPP)
            return withTimeout(CONNECT_TIMEOUT_MS) {
                val socket = device.createRfcommSocketToServiceRecord(uuid)
                pendingSocket = socket
                try {
                    withContext(Dispatchers.IO) { socket.connect() }
                    socket
                } catch (e: Exception) {
                    runCatching { socket.close() }
                    throw e
                } finally {
                    if (pendingSocket === socket) pendingSocket = null
                }
            }
        }
    }
}
