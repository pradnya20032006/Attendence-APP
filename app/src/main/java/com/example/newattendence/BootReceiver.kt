package com.example.newattendence

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log

class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context?, intent: Intent?) {
        if (intent?.action == Intent.ACTION_BOOT_COMPLETED && context != null) {
            Log.d("BootReceiver", "Device rebooted → starting services")

            // Start GeofenceService
            val geofenceIntent = Intent(context, GeofenceService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(geofenceIntent)
            } else {
                context.startService(geofenceIntent)
            }

            // Start StudentService
            val studentServiceIntent = Intent(context, StudentService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(studentServiceIntent)
            } else {
                context.startService(studentServiceIntent)
            }
        }
    }
}
