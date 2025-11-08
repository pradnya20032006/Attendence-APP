package com.example.newattendence

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingEvent
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import java.text.SimpleDateFormat
import java.util.*

class GeofenceBroadcastReceiver : BroadcastReceiver() {

    private val firestore = FirebaseFirestore.getInstance()
    private val auth = FirebaseAuth.getInstance()
    private val TAG = "GeofenceReceiver"

    override fun onReceive(context: Context, intent: Intent) {
        val geofencingEvent = GeofencingEvent.fromIntent(intent) ?: run {
            Log.e(TAG, "Null geofencing event")
            return
        }

        if (geofencingEvent.hasError()) {
            Log.e(TAG, "Geofencing event error: ${geofencingEvent.errorCode}")
            return
        }

        val transition = geofencingEvent.geofenceTransition
        val geofences = geofencingEvent.triggeringGeofences ?: emptyList()
        val currentUserId = auth.currentUser?.uid ?: run {
            Log.w(TAG, "No logged-in user, ignoring geofence event")
            return
        }

        val now = Timestamp.now()
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())

        geofences.forEach { gf ->
            val classId = gf.requestId

            when (transition) {
                Geofence.GEOFENCE_TRANSITION_ENTER -> {
                    Log.i(TAG, "ENTER geofence: $classId")

                    val tempDocId = "${currentUserId}_$classId"
                    val entryData = hashMapOf(
                        "studentId" to currentUserId,
                        "classId" to classId,
                        "entryTimestamp" to now
                    )
                    firestore.collection("presence_temp").document(tempDocId)
                        .set(entryData)
                        .addOnSuccessListener { Log.d(TAG, "Entry timestamp saved") }
                        .addOnFailureListener { e -> Log.e(TAG, "Failed to save entry: ${e.message}") }
                }

                Geofence.GEOFENCE_TRANSITION_EXIT -> {
                    Log.i(TAG, "EXIT geofence: $classId")

                    firestore.collection("classes").document(classId).get()
                        .addOnSuccessListener { classDoc ->
                            if (!classDoc.exists()) return@addOnSuccessListener

                            val startTimeStr = classDoc.getString("startTime") ?: "--:--"
                            val endTimeStr = classDoc.getString("endTime") ?: "--:--"
                            val className = classDoc.getString("className") ?: classId

                            val sdf = SimpleDateFormat("HH:mm", Locale.getDefault())
                            val classEndDate: Date? = runCatching { sdf.parse(endTimeStr) }.getOrNull()
                            val exitTimestamp = Timestamp.now()
                            val tempDocId = "${currentUserId}_$classId"

                            firestore.collection("presence_temp").document(tempDocId).get()
                                .addOnSuccessListener { tempDoc ->
                                    val entryTimestamp = tempDoc.getTimestamp("entryTimestamp")
                                    val attendanceStatus = when {
                                        entryTimestamp == null -> "ExitedWithoutEntry"
                                        classEndDate != null && exitTimestamp.toDate() >= classEndDate -> "Present"
                                        else -> "LeftEarly"
                                    }

                                    firestore.collection("attendance")
                                        .document(className)
                                        .collection(today)
                                        .document(currentUserId)
                                        .set(
                                            hashMapOf(
                                                "studentId" to currentUserId,
                                                "classId" to classId,
                                                "className" to className,
                                                "entryTimestamp" to entryTimestamp,
                                                "exitTimestamp" to exitTimestamp,
                                                "status" to attendanceStatus,
                                                "recordedAt" to Timestamp.now()
                                            )
                                        )

                                    firestore.collection("presence_temp").document(tempDocId).delete()
                                }
                                .addOnFailureListener { e -> Log.e(TAG, "Failed to read presence_temp: ${e.message}") }
                        }
                        .addOnFailureListener { e -> Log.e(TAG, "Failed to read class doc: ${e.message}") }
                }

                else -> Log.w(TAG, "Unknown geofence transition $transition for ${gf.requestId}")
            }
        }
    }

}
