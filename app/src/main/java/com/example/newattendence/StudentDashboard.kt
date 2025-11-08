package com.example.newattendence

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import com.google.android.gms.location.LocationServices
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import java.text.SimpleDateFormat
import java.util.*

class StudentDashboard : AppCompatActivity() {

    private lateinit var db: FirebaseFirestore
    private lateinit var auth: FirebaseAuth
    private val geofencingClient by lazy { LocationServices.getGeofencingClient(this) }

    private lateinit var btnLoad: Button
    private lateinit var btnChooseSubjects: Button
    private lateinit var lvClasses: ListView

    private var selectedSubjects = mutableListOf<String>()
    private val REQUEST_LOCATION_PERMISSIONS = 1001

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_student_dashboard)

        db = FirebaseFirestore.getInstance()
        auth = FirebaseAuth.getInstance()

        btnLoad = findViewById(R.id.btnLoadClasses)
        btnChooseSubjects = findViewById(R.id.btnChooseSubjects)
        lvClasses = findViewById(R.id.lvClasses)

        // Load user subjects from Firestore
        auth.currentUser?.uid?.let { uid ->
            db.collection("users").document(uid).get()
                .addOnSuccessListener { doc ->
                    selectedSubjects = (doc.get("subjects") as? List<String>)?.toMutableList() ?: mutableListOf()
                }
        }

        if (hasLocationPermissions()) startGeofenceService()

        btnLoad.setOnClickListener {
            if (!hasLocationPermissions()) requestNecessaryPermissions()
            else loadAndDisplayClasses()
        }

        btnChooseSubjects.setOnClickListener { openSubjectChooser() }
    }

    private fun openSubjectChooser() {
        db.collection("classes").get()
            .addOnSuccessListener { snapshot ->
                if (snapshot.isEmpty) {
                    Toast.makeText(this, "No classes available", Toast.LENGTH_SHORT).show()
                    return@addOnSuccessListener
                }

                val subjects = snapshot.documents.mapNotNull { it.getString("className") }
                val checked = subjects.map { selectedSubjects.contains(it) }.toBooleanArray()

                AlertDialog.Builder(this)
                    .setTitle("Select Subjects")
                    .setMultiChoiceItems(subjects.toTypedArray(), checked) { _, which, isChecked ->
                        val subject = subjects[which]
                        if (isChecked) selectedSubjects.add(subject) else selectedSubjects.remove(subject)
                    }
                    .setPositiveButton("Save") { _, _ -> saveSelectedSubjects() }
                    .setNegativeButton("Cancel", null)
                    .show()
            }
    }

    private fun saveSelectedSubjects() {
        val uid = auth.currentUser?.uid ?: return
        db.collection("users").document(uid)
            .update("subjects", selectedSubjects)
            .addOnSuccessListener {
                Toast.makeText(this, "Subjects saved", Toast.LENGTH_SHORT).show()
                loadAndDisplayClasses()
            }
            .addOnFailureListener {
                Toast.makeText(this, "Failed to save subjects", Toast.LENGTH_SHORT).show()
            }
    }

    private fun hasLocationPermissions(): Boolean {
        val fine = ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val background = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED
        } else true
        return fine && coarse && background
    }

    private fun requestNecessaryPermissions() {
        val perms = mutableListOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) perms.add(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
        ActivityCompat.requestPermissions(this, perms.toTypedArray(), REQUEST_LOCATION_PERMISSIONS)
    }

    private fun startGeofenceService() {
        val serviceIntent = Intent(this, GeofenceService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(serviceIntent)
        else startService(serviceIntent)
    }

    private fun loadAndDisplayClasses() {
        if (selectedSubjects.isEmpty()) {
            Toast.makeText(this, "No subjects selected", Toast.LENGTH_SHORT).show()
            return
        }

        val today = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        val currentUserId = auth.currentUser?.uid ?: return

        db.collection("classes").get()
            .addOnSuccessListener { snapshot ->
                val classesList = mutableListOf<String>()

                val classDocs = snapshot.documents.filter { doc ->
                    selectedSubjects.contains(doc.getString("className"))
                }

                if (classDocs.isEmpty()) {
                    Toast.makeText(this, "No classes to display", Toast.LENGTH_SHORT).show()
                    return@addOnSuccessListener
                }

                // Fetch attendance for each class
                classDocs.forEach { doc ->
                    val className = doc.getString("className") ?: return@forEach
                    val startTime = doc.getString("startTime") ?: "--:--"
                    val endTime = doc.getString("endTime") ?: "--:--"

                    db.collection("attendance").document(className).collection(today)
                        .document(currentUserId)
                        .get()
                        .addOnSuccessListener { attDoc ->
                            val status = attDoc.getString("status") ?: "Absent"
                            classesList.add("$className ($startTime - $endTime) - $status")

                            // Update ListView after all attendance fetched
                            val adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, classesList)
                            lvClasses.adapter = adapter
                        }
                        .addOnFailureListener {
                            classesList.add("$className ($startTime - $endTime) - Absent")
                            val adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, classesList)
                            lvClasses.adapter = adapter
                        }
                }
            }
            .addOnFailureListener {
                Toast.makeText(this, "Failed to load classes", Toast.LENGTH_SHORT).show()
            }
    }
}
