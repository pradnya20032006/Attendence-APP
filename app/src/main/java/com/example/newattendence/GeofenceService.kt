package com.example.newattendence

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingRequest
import com.google.android.gms.location.LocationServices
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

class GeofenceService : Service() {

    private val TAG = "GeofenceService"
    private val firestore = FirebaseFirestore.getInstance()
    private val auth = FirebaseAuth.getInstance()
    private val geofencingClient by lazy { LocationServices.getGeofencingClient(this) }

    override fun onCreate() {
        super.onCreate()
        startForegroundServiceNotification()
        registerStudentGeofences()
    }

    private fun startForegroundServiceNotification() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                "geofence_channel",
                "Geofence Service",
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }

        val notification: Notification = NotificationCompat.Builder(this, "geofence_channel")
            .setContentTitle("GeoFence Attendance")
            .setContentText("Tracking your class attendance automatically")
            .setSmallIcon(R.mipmap.ic_launcher)
            .build()

        startForeground(1, notification)
    }

    private fun registerStudentGeofences() {
        val currentUser = auth.currentUser ?: run {
            Log.w(TAG, "No logged-in user found")
            return
        }

        firestore.collection("users").document(currentUser.uid).get()
            .addOnSuccessListener { userDoc ->
                val subjects = userDoc.get("subjects") as? List<String> ?: emptyList()
                if (subjects.isEmpty()) return@addOnSuccessListener

                firestore.collection("classes").get()
                    .addOnSuccessListener { classSnapshot ->
                        val geofenceList = ArrayList<Geofence>()
                        for (doc in classSnapshot.documents) {
                            val className = doc.getString("className") ?: continue
                            if (!subjects.contains(className)) continue

                            val classId = doc.id
                            val lat = doc.getDouble("latitude") ?: 0.0
                            val lng = doc.getDouble("longitude") ?: 0.0
                            val radius = (doc.getDouble("radius") ?: 50.0).toFloat()

                            val geofence = Geofence.Builder()
                                .setRequestId(classId)
                                .setCircularRegion(lat, lng, radius)
                                .setExpirationDuration(Geofence.NEVER_EXPIRE)
                                .setTransitionTypes(
                                    Geofence.GEOFENCE_TRANSITION_ENTER or
                                            Geofence.GEOFENCE_TRANSITION_EXIT
                                )
                                .build()
                            geofenceList.add(geofence)
                        }

                        if (geofenceList.isEmpty()) return@addOnSuccessListener

                        val geofencingRequest = GeofencingRequest.Builder()
                            .setInitialTrigger(GeofencingRequest.INITIAL_TRIGGER_ENTER)
                            .addGeofences(geofenceList)
                            .build()

                        val pendingIntent = GeofenceHelper.getGeofencePendingIntent(this)
                        if (ActivityCompat.checkSelfPermission(
                                this,
                                Manifest.permission.ACCESS_FINE_LOCATION
                            ) != PackageManager.PERMISSION_GRANTED
                        ) return@addOnSuccessListener

                        geofencingClient.removeGeofences(pendingIntent).addOnCompleteListener {
                            geofencingClient.addGeofences(geofencingRequest, pendingIntent)
                                .addOnSuccessListener {
                                    Log.i(TAG, "Geofences registered for ${geofenceList.size} subjects")
                                }
                                .addOnFailureListener { e ->
                                    Log.e(TAG, "Failed to add geofences: ${e.message}")
                                }
                        }
                    }
            }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY
    override fun onBind(intent: Intent?): IBinder? = null
}
