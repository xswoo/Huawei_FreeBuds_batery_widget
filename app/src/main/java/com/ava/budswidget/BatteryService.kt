package com.ava.budswidget

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import java.io.IOException
import java.util.UUID

/**
 * Keeps an RFCOMM link to the earbuds while they are connected, asks for battery
 * every minute and listens for the battery notifications the buds push on change.
 */
class BatteryService : Service() {

    companion object {
        const val ACTION_START = "com.ava.budswidget.START"
        const val ACTION_REFRESH = "com.ava.budswidget.REFRESH"
        const val ACTION_STOP = "com.ava.budswidget.STOP"
        private const val CHANNEL = "buds"
        private const val NOTIF_ID = 1
        /** Power saving polls at least this rarely; the buds still push their own battery updates (01 27). */
        private const val POLL_SAVE_MIN = 5
        private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

        fun start(ctx: Context, action: String = ACTION_START) {
            val i = Intent(ctx, BatteryService::class.java).setAction(action)
            try {
                ctx.startForegroundService(i)
            } catch (e: Exception) {
                DebugLog.add(ctx, "Service start refused: ${e.javaClass.simpleName}: ${e.message}")
            }
        }
    }

    @Volatile private var worker: Thread? = null
    @Volatile private var socket: BluetoothSocket? = null
    @Volatile private var stopping = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        goForeground()
        when (intent?.action) {
            ACTION_STOP -> { shutdown(); return START_NOT_STICKY }
            ACTION_REFRESH -> if (worker?.isAlive == true) { sendBatteryRead(); return START_NOT_STICKY }
        }
        if (worker?.isAlive != true) {
            stopping = false
            worker = Thread({ runSession() }, "buds-rfcomm").also { it.start() }
        }
        return START_NOT_STICKY
    }

    private fun goForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.notif_channel), NotificationManager.IMPORTANCE_MIN)
        )
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val n = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notif)
            .setContentTitle(getString(R.string.notif_title))
            .setContentIntent(open)
            .setOngoing(true)
            .build()
        startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
    }

    private fun shutdown() {
        stopping = true
        try { socket?.close() } catch (_: IOException) {}
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        stopping = true
        try { socket?.close() } catch (_: IOException) {}
        super.onDestroy()
    }

    @SuppressLint("MissingPermission")
    private fun findDevice(): BluetoothDevice? {
        val adapter = getSystemService(BluetoothManager::class.java)?.adapter ?: return null
        if (!adapter.isEnabled) return null
        DeviceStore.address(this)?.let { return adapter.getRemoteDevice(it) }
        val found = adapter.bondedDevices.firstOrNull { DeviceStore.looksLikeBuds(it.name) }
        found?.let { DeviceStore.setAddress(this, it.address) }
        return found
    }

    @SuppressLint("MissingPermission")
    private fun connect(device: BluetoothDevice): BluetoothSocket? {
        val strategies: List<Pair<String, () -> BluetoothSocket>> = listOf(
            "uuid" to { device.createRfcommSocketToServiceRecord(SPP_UUID) },
            "insecure-uuid" to { device.createInsecureRfcommSocketToServiceRecord(SPP_UUID) },
            "channel-1" to {
                device.javaClass.getMethod("createRfcommSocket", Int::class.javaPrimitiveType)
                    .invoke(device, 1) as BluetoothSocket
            },
        )
        for ((name, make) in strategies) {
            if (stopping) return null
            try {
                val s = make()
                s.connect()
                DebugLog.add(this, "Connected via $name")
                return s
            } catch (e: Exception) {
                DebugLog.add(this, "Connect via $name failed: ${e.javaClass.simpleName}: ${e.message}")
            }
        }
        return null
    }

    private fun runSession() {
        try {
            val device = findDevice()
            if (device == null) {
                DebugLog.add(this, "No earbuds found (pick them in the app)")
                return
            }
            var s: BluetoothSocket? = null
            for (attempt in 1..3) {
                s = connect(device)
                if (s != null || stopping) break
                Thread.sleep(2500)
            }
            if (s == null) {
                BudsState.setDisconnected(this)
                return
            }
            socket = s
            val poller = Thread({
                try {
                    while (!stopping && socket?.isConnected == true) {
                        sendBatteryRead()
                        val minutes = Look.pollMinutes(this).let { if (Look.powerSave(this)) maxOf(it, POLL_SAVE_MIN) else it }
                        Thread.sleep(minutes * 60_000L)
                    }
                } catch (_: InterruptedException) {}
            }, "buds-poll").also { it.start() }

            val parser = Mbb.Parser()
            val buf = ByteArray(1024)
            val input = s.inputStream
            while (!stopping) {
                val n = input.read(buf)
                if (n < 0) break
                for (p in parser.feed(buf, n) { bad -> DebugLog.add(this, "Bad CRC: ${bad.toHex()}") }) {
                    handlePacket(p)
                }
            }
            poller.interrupt()
        } catch (e: IOException) {
            if (!stopping) DebugLog.add(this, "Link closed: ${e.message}")
        } catch (e: Exception) {
            DebugLog.add(this, "Error: ${e.javaClass.simpleName}: ${e.message}")
        } finally {
            try { socket?.close() } catch (_: IOException) {}
            socket = null
            BudsState.setDisconnected(this)
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun sendBatteryRead() {
        val s = socket ?: return
        try {
            synchronized(s) {
                s.outputStream.write(Mbb.readRequest(Mbb.CMD_BATTERY_READ, listOf(1, 2, 3)))
                s.outputStream.flush()
            }
        } catch (e: IOException) {
            DebugLog.add(this, "Write failed: ${e.message}")
        }
    }

    private fun handlePacket(p: Mbb.Packet) {
        if (!p.isCmd(Mbb.CMD_BATTERY_READ) && !p.isCmd(Mbb.CMD_BATTERY_NOTIFY)) return
        DebugLog.add(this, "Battery $p")
        fun pct(b: Byte): Int = (b.toInt() and 0xFF).let { if (it in 0..100) it else -1 }

        val prev = BudsState.load(this)
        val global = p.params[1]?.takeIf { it.size == 1 }?.let { pct(it[0]) }
        val tws = p.params[2]?.takeIf { it.size >= 3 }
        val left = tws?.let { pct(it[0]) } ?: global ?: prev.left
        val right = tws?.let { pct(it[1]) } ?: global ?: prev.right
        val case = tws?.let { pct(it[2]) } ?: prev.case
        BudsState.save(this, BudsState(true, left, right, case, System.currentTimeMillis()))
    }
}
