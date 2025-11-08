package com.example.newattendence

import android.Manifest
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.ActivityCompat
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingClient
import com.google.android.gms.location.LocationServices
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

class StudentService : Service() {

    private val TAG = "StudentService"
    private lateinit var geofencingClient: GeofencingClient
    private lateinit var firestore: FirebaseFirestore
    private lateinit var auth: FirebaseAuth

    private val DEFAULT_RADIUS = 50f // in meters

    override fun onCreate() {
        super.onCreate()
        geofencingClient = LocationServices.getGeofencingClient(this)
        firestore = FirebaseFirestore.getInstance()
        auth = FirebaseAuth.getInstance()

        if (auth.currentUser != null) registerStudentGeofences()
    }

    private fun registerStudentGeofences() {
        val userId = auth.currentUser!!.uid

        // Get the subjects/classes the student is enrolled in
        firestore.collection("users").document(userId).get()
            .addOnSuccessListener { userDoc ->
                val subjects = userDoc.get("subjects") as? List<String> ?: emptyList()
                if (subjects.isEmpty()) {
                    Log.w(TAG, "No subjects selected for student.")
                    return@addOnSuccessListener
                }

                firestore.collection("classes")
                    .whereIn("className", subjects)
                    .get()
                    .addOnSuccessListener { snapshot ->
                        val geofences = mutableListOf<Geofence>()

                        for (doc in snapshot.documents) {
                            val classId = doc.getString("className") ?: continue
                            val lat = doc.getDouble("latitude")?.toFloat() ?: continue
                            val lng = doc.getDouble("longitude")?.toFloat() ?: continue

                            val geofence = Geofence.Builder()
                                .setRequestId(classId)
                                .setCircularRegion(lat.toDouble(), lng.toDouble(), DEFAULT_RADIUS)
                                .setExpirationDuration(Geofence.NEVER_EXPIRE)
                                .setTransitionTypes(Geofence.GEOFENCE_TRANSITION_ENTER or Geofence.GEOFENCE_TRANSITION_EXIT)
                                .build()

                            geofences.add(geofence)
                        }

                        if (geofences.isNotEmpty()) addGeofencesToClient(geofences)
                        else Log.w(TAG, "No valid geofences to register.")
                    }
                    .addOnFailureListener { e -> Log.e(TAG, "Failed to fetch classes: ${e.message}") }
            }
            .addOnFailureListener { e -> Log.e(TAG, "Failed to fetch user subjects: ${e.message}") }
    }

    private fun addGeofencesToClient(geofences: List<Geofence>) {
        if (ActivityCompat.checkSelfPermission(
                this,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            Log.e(TAG, "Location permission not granted. Cannot add geofences.")
            return
        }

        val pendingIntent = GeofenceHelper.getGeofencePendingIntent(this)
        geofencingClient.addGeofences(GeofenceHelper.buildGeofencingRequest(geofences), pendingIntent)
            .addOnSuccessListener { Log.d(TAG, "Student geofences added successfully.") }
            .addOnFailureListener { e -> Log.e(TAG, "Failed to add geofences: ${e.message}") }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Keep service running
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
