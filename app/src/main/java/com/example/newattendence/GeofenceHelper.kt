package com.example.newattendence

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.ActivityCompat
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingClient
import com.google.android.gms.location.GeofencingRequest

object GeofenceHelper {

    private const val TAG = "GeofenceHelper"
    private var geofencePendingIntent: PendingIntent? = null

    fun getGeofencePendingIntent(context: Context): PendingIntent {
        if (geofencePendingIntent != null) return geofencePendingIntent!!

        val intent = Intent(context.applicationContext, GeofenceBroadcastReceiver::class.java)
        geofencePendingIntent = PendingIntent.getBroadcast(
            context.applicationContext,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        )
        return geofencePendingIntent!!
    }

    fun buildGeofence(
        id: String,
        lat: Double,
        lng: Double,
        radius: Float,
        transitionTypes: Int = Geofence.GEOFENCE_TRANSITION_ENTER or Geofence.GEOFENCE_TRANSITION_EXIT
    ): Geofence {
        return Geofence.Builder()
            .setRequestId(id)
            .setCircularRegion(lat, lng, radius)
            .setTransitionTypes(transitionTypes)
            .setExpirationDuration(Geofence.NEVER_EXPIRE)
            .build()
    }

    fun buildGeofencingRequest(geofences: List<Geofence>): GeofencingRequest {
        return GeofencingRequest.Builder()
            .setInitialTrigger(GeofencingRequest.INITIAL_TRIGGER_ENTER)
            .addGeofences(geofences)
            .build()
    }

    fun addGeofences(
        context: Context,
        geofencingClient: GeofencingClient,
        geofences: List<Geofence>
    ) {
        if (geofences.isEmpty()) {
            Log.w(TAG, "No geofences to add.")
            return
        }

        if (ActivityCompat.checkSelfPermission(
                context,
                android.Manifest.permission.ACCESS_FINE_LOCATION
            ) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            Log.e(TAG, "Location permission not granted, cannot add geofences.")
            return
        }

        val request = buildGeofencingRequest(geofences)
        val pendingIntent = getGeofencePendingIntent(context)

        geofencingClient.addGeofences(request, pendingIntent)
            .addOnSuccessListener {
                Log.d(TAG, "Successfully added ${geofences.size} geofences.")
            }
            .addOnFailureListener { e ->
                Log.e(TAG, "Failed to add geofences: ${e.message}", e)
            }
    }

    fun removeGeofences(context: Context, geofencingClient: GeofencingClient) {
        val pendingIntent = getGeofencePendingIntent(context)
        geofencingClient.removeGeofences(pendingIntent)
            .addOnSuccessListener {
                Log.d(TAG, "Geofences removed successfully.")
            }
            .addOnFailureListener { e ->
                Log.e(TAG, "Failed to remove geofences: ${e.message}", e)
            }
    }
}
