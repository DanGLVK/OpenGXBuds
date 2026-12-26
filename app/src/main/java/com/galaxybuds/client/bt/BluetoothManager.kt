package com.galaxybuds.client.bt

import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import android.util.Log
import com.galaxybuds.client.GalaxyBudsClientApp
import com.galaxybuds.client.core.Models
import com.galaxybuds.client.core.MsgId
import com.galaxybuds.client.core.SppMessage
import com.galaxybuds.client.core.Uuids
import com.galaxybuds.client.device.DeviceSpecHelper
import com.galaxybuds.client.protocol.SppMessageReceiver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.OutputStream
import java.util.UUID
import java.util.concurrent.ConcurrentLinkedQueue

/**
 * RFCOMM connection handling.
 *
 * Key optimizations over the original:
 * - Uses a primitive [ByteArray] ring-buffer instead of boxed MutableList<Byte>
 * - Blocking socket read on a parked thread instead of available()+delay() polling
 * - A separate writer wakes only when messages are queued
 * - Drains the full transmitter queue per write burst (not just 1 msg)
 * - Single [Mutex] guards socket access to prevent connect/disconnect races
 * - Keep-alive interval raised to avoid flooding the BT channel
 * - [incomingBuffer] is synchronized via [bufferMutex] instead of `synchronized{}`
 */
object BluetoothManager {
    private const val TAG = "BudsBT"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val transmitterQueue = ConcurrentLinkedQueue<ByteArray>()
    private val socketMutex = Mutex() // guards connect/disconnect/socket-swap races

    private val _connectionState = MutableStateFlow(false)
    val connectionState = _connectionState.asStateFlow()

    private val _events = MutableSharedFlow<Event>(extraBufferCapacity = 64)
    val events = _events.asSharedFlow()

    sealed class Event {
        object Connecting : Event()
        object Connected : Event()
        data class Disconnected(val message: String) : Event()
        data class Error(val message: String) : Event()
    }

    // Single source of truth — no separate @Volatile isConnected
    val isConnected: Boolean get() = _connectionState.value

    @Volatile
    private var model: Models = Models.NULL

    /** MAC of the live connection, so repeat connect() calls can be ignored. */
    @Volatile
    private var connectedAddress: String? = null

    // Written under socketMutex from connect/disconnect, read by the service
    // and conn-check loops without a lock — so visibility must be guaranteed.
    @Volatile
    private var socket: BluetoothSocket? = null
    @Volatile
    private var readerJob: Job? = null
    @Volatile
    private var writerJob: Job? = null
    @Volatile
    private var connCheckJob: Job? = null

    /**
     * Wakes the writer when [transmitterQueue] has something in it. Conflated
     * because the queue itself carries the data: one pending wakeup is enough
     * for any burst, and repeated sends must not grow a backlog of signals.
     */
    private val writeSignal = Channel<Unit>(Channel.CONFLATED)

    // ---------- Primitive incoming buffer (replaces MutableList<Byte>) ----------
    private const val INCOMING_BUFFER_INITIAL = 512

    /** Size of the reusable buffer handed to the blocking socket read. */
    private const val READ_BUFFER_SIZE = 4096

    /** Retained undecodable bytes past this size are dropped (OOM guard). */
    private const val MAX_INCOMING_BUFFER = 64 * 1024
    private var incomingBuffer = ByteArray(INCOMING_BUFFER_INITIAL)
    private var incomingWritePos = 0
    private val bufferMutex = Mutex()

    @Volatile
    private var lastDataTime = 0L

    @Volatile
    private var lastKeepAliveSent = 0L

    /**
     * True while the UI is up and therefore asking the earbuds for data.
     *
     * The 45 s watchdog and the 6 s keep-alive only make sense while something
     * expects packets — the 40 s status refresh in DeviceViewModel is the only
     * request the earbuds reliably answer. In the background the link is idle,
     * not dead: enforcing the timeout there closed a healthy socket about a
     * minute after the screen went off, and the service reconnected every time,
     * which is what looked like the earbuds dropping on their own.
     */
    @Volatile
    private var expectingData = false

    /** Called from DeviceViewModel.setUiVisible; see [expectingData]. */
    fun setExpectingData(expecting: Boolean) {
        if (expecting && !expectingData) {
            // Grace window: the idle time before the screen came back must not
            // count against the first request.
            lastDataTime = System.currentTimeMillis()
        }
        expectingData = expecting
    }

    // -------------------------- public API --------------------------

    fun connect(macAddress: String, uuid: String, targetModel: Models) {
        // A rename holds the RFCOMM channel through SMEP; opening SPP now
        // would either fail or race the temporary connection.
        if (SmepRenameSession.isActive) return
        if (!isBluetoothEnabled()) {
            emitEvent(Event.Error("Bluetooth is not enabled"))
            return
        }

        scope.launch {
            socketMutex.withLock {
                if (SmepRenameSession.isActive) return@withLock
                // Three independent callers ask for a connection: the A2DP
                // receiver and BluetoothProfile listener (the phone
                // auto-connecting the earbuds) and the background service's
                // retry loop. Tearing down and re-opening an already healthy
                // socket made the earbuds appear to drop on their own, and cost
                // a full reconnect each time.
                if (isConnected && connectedAddress.equals(macAddress, ignoreCase = true)) return@withLock

                try {
                    // Silent cleanup: this is not a user-visible disconnect, and
                    // announcing one reset the UI (and cleared the battery) at the
                    // start of every connection attempt.
                    disconnectInternal(notify = false)
                    emitEvent(Event.Connecting)

                    val adapter = getBluetoothAdapter()
                        ?: throw IllegalStateException("No Bluetooth adapter available")
                    val device: BluetoothDevice = adapter.getRemoteDevice(macAddress)

                    val sock = connectWithFallback(device, uuid)
                    socket = sock
                    model = targetModel
                    connectedAddress = macAddress
                    lastDataTime = System.currentTimeMillis()
                    setConnected(true)
                    Log.i(TAG, "connected to $macAddress")
                    startServiceCheck()
                    emitEvent(Event.Connected)
                } catch (e: CancellationException) {
                    throw e // don't swallow cancellation
                } catch (e: Exception) {
                    socket?.closeSafely()
                    socket = null
                    setConnected(false)
                    emitEvent(Event.Error("Connection error: ${e.message}"))
                }
            }
        }
    }

    fun disconnect() {
        scope.launch {
            socketMutex.withLock {
                disconnectInternal()
            }
        }
    }

    /** Cleanly drops the normal session before a temporary SMEP connection. */
    suspend fun disconnectForAlternative() {
        socketMutex.withLock {
            disconnectInternal(notify = false)
        }
    }

    /** Returns false when the message was not queued (disconnected). */
    fun send(data: ByteArray): Boolean {
        if (SmepRenameSession.isActive) return false
        if (isConnected) {
            transmitterQueue.add(data)
            writeSignal.trySend(Unit)
            return true
        }
        return false
    }

    // -------------------------- internals --------------------------

    /**
     * Closes sockets, cancels loops and clears everything the next connection
     * must not inherit (queue, partial decoded bytes, cached revisions).
     * Shared by the graceful disconnect and the ungraceful-disconnection path:
     * the ungraceful path used to skip the cleanup, so the reconnect flushed
     * obsolete queued commands and leftover partial frames into the new socket.
     *
     * @return true when a socket was actually open
     */
    private suspend fun teardownConnection(): Boolean {
        val closing = socket
        val hadSocket = closing != null
        connCheckJob?.cancel()
        connCheckJob = null
        readerJob?.cancel()
        readerJob = null
        writerJob?.cancel()
        writerJob = null
        // Clear the field before closing: both loops compare the socket they
        // started with against this field, so an intentional close must not look
        // like a fault and emit a second Disconnected event.
        socket = null
        connectedAddress = null
        closing?.closeSafely()

        transmitterQueue.clear()
        DeviceSpecHelper.resetCachedRevisions()

        // Always reset the incoming frame buffer under its mutex so stale
        // partial bytes from the previous connection cannot corrupt the next.
        bufferMutex.withLock {
            incomingWritePos = 0
        }
        return hadSocket
    }

    /**
     * @param notify false for the cleanup that precedes a connect attempt: the
     *   caller is about to emit Connecting, and a Disconnected in between made
     *   the UI flash "disconnected" and wipe the battery display.
     */
    private suspend fun disconnectInternal(notify: Boolean = true) {
        teardownConnection()
        setConnected(false)
        if (notify) {
            Log.i(TAG, "disconnected")
            emitEvent(Event.Disconnected("Disconnected"))
        }
    }

    private fun setConnected(v: Boolean) {
        _connectionState.value = v
    }

    private fun emitEvent(event: Event) {
        _events.tryEmit(event)
    }

    /**
     * Try the provided [uuid] first, then fall back to [Uuids.SPP_STANDARD].
     * Each attempt has a 6 s timeout.
     */
    private suspend fun connectWithFallback(device: BluetoothDevice, uuid: String): BluetoothSocket {
        // Attempt 1 — primary UUID
        try {
            return connectSocket(device, uuid)
        } catch (_: Exception) {
            // swallow and try fallback
        }

        // Attempt 2 — standard SPP (skip if that's what we just tried)
        if (uuid != Uuids.SPP_STANDARD) {
            return connectSocket(device, Uuids.SPP_STANDARD)
        }

        throw IOException("Connection failed: Device unreachable")
    }

    private suspend fun connectSocket(device: BluetoothDevice, uuid: String): BluetoothSocket {
        return withTimeout(6000) {
            val sock = device.createRfcommSocketToServiceRecord(UUID.fromString(uuid))
            try {
                withContext(Dispatchers.IO) { sock.connect() }
                sock
            } catch (e: Exception) {
                sock.closeSafely()
                throw e
            }
        }
    }

    // -------------------------- service loop --------------------------

    private fun startServiceCheck() {
        connCheckJob?.cancel()
        connCheckJob = scope.launch {
            while (true) {
                delay(2000)
                val s = socket

                if (s == null || !s.isConnected) {
                    handleDisconnection(s, "Socket disconnected")
                    break
                }

                val now = System.currentTimeMillis()
                // A tight timeout here killed healthy but quiet links: the
                // earbuds can stay silent through a keep-alive, and 15 s was not
                // enough for a slow answer. A dead socket is reported by the
                // reader anyway; this is only the last resort, and only while
                // the UI is actually waiting for packets — an idle background
                // link is not a dead one.
                if (expectingData && now - lastDataTime > 45_000) {
                    handleDisconnection(s, "Connection timed out (no data for 45s)")
                    break
                }

                // Keep-alive: request status only after 6 s of silence — and at
                // most once per idle window. The 2 s tick used to queue a new
                // request on every pass, 3 round-trips per idle period. Only
                // while the UI is up: with nothing expecting the answer this was
                // a wakeup every 6 s that the earbuds never replied to.
                if (expectingData && now - lastDataTime > 6_000 && now - lastKeepAliveSent > 6_000) {
                    lastKeepAliveSent = now
                    send(SppMessage(MsgId.EXTENDED_STATUS_UPDATED, model = model).encode())
                }
            }
        }

        readerJob?.cancel()
        writerJob?.cancel()
        readerJob = scope.launch { bluetoothReadLoop() }
        writerJob = scope.launch { bluetoothWriteLoop() }
    }

    private suspend fun handleDisconnection(expectedSocket: BluetoothSocket?, reason: String) {
        socketMutex.withLock {
            // A late fault from an already-replaced socket must not tear down
            // a freshly established connection.
            if (expectedSocket != null && socket !== expectedSocket) return@withLock
            if (expectedSocket == null && socket == null) return@withLock
            Log.w(TAG, "connection lost: $reason")
            teardownConnection()
            setConnected(false)
            emitEvent(Event.Disconnected(reason))
        }
    }

    /**
     * Blocks on the socket until the earbuds send something.
     *
     * The old loop called `available()` and slept 10 ms, i.e. 100 wakeups a
     * second on an idle connection; on a phone that was ~10% of a core burned
     * for nothing. `read()` parks the thread instead. Closing the socket in
     * [teardownConnection] is what unblocks it, so cancellation does not need
     * to interrupt the native call.
     */
    private suspend fun bluetoothReadLoop() {
        val s = socket ?: return
        val inputStream = try {
            s.inputStream
        } catch (e: IOException) {
            handleDisconnection(s, "Read error: ${e.message}")
            return
        }

        // Reused across reads: handleIncomingData copies the bytes it retains.
        val buf = ByteArray(READ_BUFFER_SIZE)
        while (true) {
            val read = try {
                inputStream.read(buf)
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                // "socket closed" from teardown must not be reported as a fault.
                if (socket === s) handleDisconnection(s, "Read error: ${e.message}")
                return
            } catch (e: Exception) {
                if (socket === s) {
                    handleDisconnection(s, "Read error: ${e.javaClass.simpleName}: ${e.message}")
                }
                return
            }

            if (read < 0) {
                if (socket === s) handleDisconnection(s, "Read error: end of stream")
                return
            }
            if (read == 0) continue

            lastDataTime = System.currentTimeMillis()
            try {
                handleIncomingData(buf, read)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // One malformed packet must not stop the stream.
                emitEvent(Event.Error("Data handling error: ${e.javaClass.simpleName}: ${e.message}"))
            }
        }
    }

    /**
     * Writes queued messages as soon as they exist, then sleeps on [writeSignal].
     * An idle connection costs one parked coroutine; commands still go out
     * immediately instead of waiting for a poll tick.
     */
    private suspend fun bluetoothWriteLoop() {
        val s = socket ?: return
        val outputStream = try {
            s.outputStream
        } catch (e: IOException) {
            handleDisconnection(s, "Write error: ${e.message}")
            return
        }

        while (true) {
            writeSignal.receive()
            if (socket !== s) return
            if (!drainTransmitterQueue(s, outputStream)) return
            if (socket !== s) return
        }
    }

    /**
     * Writes every pending message in one batch.
     *
     * @return false when the socket failed and the connection was torn down.
     */
    private suspend fun drainTransmitterQueue(s: BluetoothSocket, outputStream: OutputStream): Boolean {
        if (transmitterQueue.isEmpty()) return true
        val batch = ByteArrayOutputStream(256)
        while (true) {
            val raw = transmitterQueue.poll() ?: break
            batch.write(raw)
        }
        return try {
            outputStream.write(batch.toByteArray())
            outputStream.flush()
            true
        } catch (e: IOException) {
            // A close from teardown is not a write fault.
            if (socket === s) handleDisconnection(s, "Write error: ${e.message}")
            false
        }
    }

    private suspend fun handleIncomingData(buf: ByteArray, len: Int) {
        val messages = bufferMutex.withLock {
            // Drop retained garbage that outgrew any plausible frame: with the
            // no-SOM flush fix this should only trigger on pathological streams,
            // which previously grew the buffer (and memory) without limit.
            if (incomingWritePos > MAX_INCOMING_BUFFER) {
                emitEvent(Event.Error("Dropping ${incomingWritePos}B of undecodable stream data"))
                incomingWritePos = 0
            }

            // Grow buffer if needed
            val needed = incomingWritePos + len
            if (needed > incomingBuffer.size) {
                incomingBuffer = incomingBuffer.copyOf(maxOf(needed, incomingBuffer.size * 2))
            }
            System.arraycopy(buf, 0, incomingBuffer, incomingWritePos, len)
            incomingWritePos += len

            try {
                val result = SppMessage.decodeRawChunk(incomingBuffer, incomingWritePos, model)
                // Compact: shift unread bytes to front
                val remaining = result.bytesConsumed
                if (remaining < incomingWritePos) {
                    System.arraycopy(incomingBuffer, remaining, incomingBuffer, 0, incomingWritePos - remaining)
                }
                incomingWritePos -= remaining
                result.messages
            } catch (e: Exception) {
                emitEvent(Event.Error("Data decoding error: ${e.javaClass.simpleName}: ${e.message}"))
                emptyList()
            }
        }

        for (msg in messages) {
            try {
                SppMessageReceiver.onMessageReceived(msg)
            } catch (e: Exception) {
                emitEvent(Event.Error("Data handling error: ${e.javaClass.simpleName}: ${e.message}"))
            }
        }
    }

    // -------------------------- util --------------------------

    private fun isBluetoothEnabled(): Boolean =
        getBluetoothAdapter()?.isEnabled == true

    private fun getBluetoothAdapter() =
        (GalaxyBudsClientApp.appContext.getSystemService(android.content.Context.BLUETOOTH_SERVICE)
            as android.bluetooth.BluetoothManager).adapter

    private fun BluetoothSocket.closeSafely() {
        try { close() } catch (_: IOException) {}
    }
}
