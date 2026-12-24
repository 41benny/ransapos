package id.ransapos.pos

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import java.io.IOException
import java.io.OutputStream
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

class BluetoothPrinter(private val context: Context) {
    enum class ConnectMode {
        INSECURE_SPP,
        SECURE_SPP,
        INSECURE_CHANNEL_1
    }

    private val adapter: BluetoothAdapter? = BluetoothAdapter.getDefaultAdapter()
    private val sockets = ConcurrentHashMap<String, BluetoothSocket>()
    private val addressLocks = ConcurrentHashMap<String, Any>()
    private val preferredModeByAddress = ConcurrentHashMap<String, ConnectMode>()
    private val idleDisconnectTasks = ConcurrentHashMap<String, ScheduledFuture<*>>()
    private val connectLock = Any()

    private val scheduler: ScheduledExecutorService = Executors.newSingleThreadScheduledExecutor { r ->
        Thread(r, "bt-printer-keepalive").apply { isDaemon = true }
    }

    fun hasBluetoothPermission(): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
    }

    fun getPairedDevices(): List<BluetoothDevice> {
        if (!hasBluetoothPermission()) return emptyList()
        val bluetoothAdapter = adapter ?: return emptyList()
        return bluetoothAdapter.bondedDevices?.sortedBy { it.name ?: it.address } ?: emptyList()
    }

    fun print(address: String, bytes: ByteArray) {
        if (!hasBluetoothPermission()) {
            throw PrintException("Izin Bluetooth belum diberikan.")
        }

        val bluetoothAdapter = adapter ?: throw PrintException("Bluetooth tidak tersedia di perangkat ini.")
        if (!bluetoothAdapter.isEnabled) {
            throw PrintException("Bluetooth belum aktif.")
        }

        val key = normalizeAddress(address)
        val device = bluetoothAdapter.bondedDevices?.firstOrNull { normalizeAddress(it.address) == key }
            ?: throw PrintException("Printer tidak paired.")

        synchronized(lockFor(key)) {
            idleDisconnectTasks.remove(key)?.cancel(false)
            val cached = sockets[key]
            if (cached != null && cached.isConnected) {
                try {
                    writeBytes(cached.outputStream, bytes)
                    scheduleIdleDisconnect(key)
                    return
                } catch (_: IOException) {
                    evictSocket(key)
                }
            } else if (cached != null) {
                evictSocket(key)
            }

            val fresh = openSocket(bluetoothAdapter, device, key)
            try {
                idleDisconnectTasks.remove(key)?.cancel(false)
                writeBytes(fresh.outputStream, bytes)
                scheduleIdleDisconnect(key)
            } catch (error: IOException) {
                evictSocket(key)
                throw PrintException("Printer tidak tersambung atau mati.", error)
            }
        }
    }

    /** Silently pre-warm paired printer sockets in background so actual checkout prints immediately. */
    fun warmup(addresses: Collection<String>) {
        if (scheduler.isShutdown || !hasBluetoothPermission()) return
        val targets = addresses.map { it.trim() }.filter { it.isNotEmpty() }.map { normalizeAddress(it) }.distinct()
        if (targets.isEmpty()) return

        scheduler.execute {
            val bluetoothAdapter = adapter ?: return@execute
            if (!hasBluetoothPermission() || !bluetoothAdapter.isEnabled) return@execute

            val bonded = try {
                bluetoothAdapter.bondedDevices.orEmpty()
            } catch (_: SecurityException) {
                return@execute
            }

            for (key in targets) {
                val device = bonded.firstOrNull { normalizeAddress(it.address) == key } ?: continue
                try {
                    synchronized(lockFor(key)) {
                        val existing = sockets[key]
                        if (existing != null && existing.isConnected) {
                            scheduleIdleDisconnect(key)
                            return@synchronized
                        }
                        if (existing != null) evictSocket(key)
                        openSocket(bluetoothAdapter, device, key)
                        scheduleIdleDisconnect(key)
                    }
                } catch (_: Exception) {
                    // Silent best-effort warmup; offline printers must not show error UI
                }
            }
        }
    }

    fun disconnect(address: String) {
        val key = normalizeAddress(address)
        val task = Runnable {
            synchronized(lockFor(key)) {
                evictSocket(key)
            }
        }
        if (scheduler.isShutdown) {
            task.run()
        } else {
            scheduler.execute(task)
        }
    }

    fun closeAll() {
        idleDisconnectTasks.values.forEach { it.cancel(false) }
        idleDisconnectTasks.clear()
        for (key in sockets.keys.toList()) {
            synchronized(lockFor(key)) {
                evictSocket(key)
            }
        }
        scheduler.shutdownNow()
    }

    private fun openSocket(
        bluetoothAdapter: BluetoothAdapter,
        device: BluetoothDevice,
        key: String
    ): BluetoothSocket {
        val order = connectOrderFor(preferredModeByAddress[key])
        var lastIoError: IOException? = null

        synchronized(connectLock) {
            try {
                if (bluetoothAdapter.isDiscovering) {
                    bluetoothAdapter.cancelDiscovery()
                }
            } catch (_: SecurityException) {
                // Ignore if permission state changed
            }

            for (mode in order) {
                var candidate: BluetoothSocket? = null
                try {
                    candidate = createSocket(device, mode)
                    candidate.connect()
                    preferredModeByAddress[key] = mode
                    sockets[key] = candidate
                    return candidate
                } catch (error: SecurityException) {
                    closeQuietly(candidate)
                    throw PrintException("Izin Bluetooth belum diberikan.", error)
                } catch (error: IOException) {
                    closeQuietly(candidate)
                    lastIoError = error
                } catch (error: Exception) {
                    closeQuietly(candidate)
                    lastIoError = IOException("Gagal membuka soket $mode", error)
                }
            }
        }

        throw PrintException("Printer tidak tersambung atau mati.", lastIoError)
    }

    private fun createSocket(device: BluetoothDevice, mode: ConnectMode): BluetoothSocket {
        return when (mode) {
            ConnectMode.INSECURE_SPP -> device.createInsecureRfcommSocketToServiceRecord(SPP_UUID)
            ConnectMode.SECURE_SPP -> device.createRfcommSocketToServiceRecord(SPP_UUID)
            ConnectMode.INSECURE_CHANNEL_1 -> {
                val method = device.javaClass.getMethod("createInsecureRfcommSocket", Int::class.javaPrimitiveType)
                method.invoke(device, 1) as BluetoothSocket
            }
        }
    }

    private fun writeBytes(output: OutputStream, bytes: ByteArray) {
        var offset = 0
        while (offset < bytes.size) {
            val length = minOf(CHUNK_SIZE, bytes.size - offset)
            output.write(bytes, offset, length)
            output.flush()
            offset += length
            if (offset < bytes.size) {
                SystemClock.sleep(chunkDelayMs(offset))
            }
        }
        output.flush()
    }

    private fun scheduleIdleDisconnect(key: String) {
        if (scheduler.isShutdown) return
        idleDisconnectTasks.remove(key)?.cancel(false)
        val future = scheduler.schedule({
            synchronized(lockFor(key)) {
                idleDisconnectTasks.remove(key)
                sockets.remove(key)?.let { closeQuietly(it) }
            }
        }, IDLE_DISCONNECT_MS, TimeUnit.MILLISECONDS)
        idleDisconnectTasks[key] = future
    }

    private fun evictSocket(key: String) {
        idleDisconnectTasks.remove(key)?.cancel(false)
        sockets.remove(key)?.let { closeQuietly(it) }
    }

    private fun lockFor(key: String): Any = addressLocks.getOrPut(key) { Any() }

    private fun normalizeAddress(address: String): String = address.trim().uppercase(Locale.US)

    private fun closeQuietly(socket: BluetoothSocket?) {
        if (socket == null) return
        try {
            socket.close()
        } catch (_: IOException) {
        }
    }

    companion object {
        const val CHUNK_SIZE = 64
        const val FAST_BURST_BYTES = 512
        const val FAST_INTER_CHUNK_DELAY_MS = 15L
        const val SUSTAINED_INTER_CHUNK_DELAY_MS = 130L
        private const val IDLE_DISCONNECT_MS = 300_000L
        private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

        fun chunkDelayMs(bytesSent: Int): Long =
            if (bytesSent <= FAST_BURST_BYTES) FAST_INTER_CHUNK_DELAY_MS else SUSTAINED_INTER_CHUNK_DELAY_MS

        fun connectOrderFor(preferred: ConnectMode?): List<ConnectMode> {
            val defaults = listOf(
                ConnectMode.INSECURE_SPP,
                ConnectMode.SECURE_SPP,
                ConnectMode.INSECURE_CHANNEL_1
            )
            return if (preferred == null) {
                defaults
            } else {
                listOf(preferred) + defaults.filter { it != preferred }
            }
        }
    }
}

class PrintException(message: String, cause: Throwable? = null) : Exception(message, cause)
