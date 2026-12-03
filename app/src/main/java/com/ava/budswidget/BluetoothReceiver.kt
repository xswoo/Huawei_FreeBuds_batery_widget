package com.ava.budswidget

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Starts the battery link when the earbuds connect, stops it when they disconnect. */
class BluetoothReceiver : BroadcastReceiver() {
    @SuppressLint("MissingPermission")
    override fun onReceive(ctx: Context, intent: Intent) {
        val device = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java) ?: return
        val saved = DeviceStore.address(ctx)
        val isOurs = if (saved != null) device.address == saved
        else try { DeviceStore.looksLikeBuds(device.name) } catch (_: SecurityException) { false }
        if (!isOurs) return

        when (intent.action) {
            BluetoothDevice.ACTION_ACL_CONNECTED -> {
                DebugLog.add(ctx, "Earbuds connected")
                BatteryService.start(ctx)
            }
            BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                DebugLog.add(ctx, "Earbuds disconnected")
                BudsState.setDisconnected(ctx)
                ctx.stopService(Intent(ctx, BatteryService::class.java))
            }
        }
    }
}
