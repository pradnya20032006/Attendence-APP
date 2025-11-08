package com.example.newattendence

import android.Manifest
import android.content.pm.PackageManager
import android.location.Location
import android.os.Bundle
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingClient
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import java.text.SimpleDateFormat
import java.util.*

class TeacherDashboard : AppCompatActivity() {

    private lateinit var db: FirebaseFirestore
    private lateinit var auth: FirebaseAuth
    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private lateinit var geofencingClient: GeofencingClient

    private lateinit var tvWelcomeTeacher: TextView
    private lateinit var etClassName: EditText
    private lateinit var etStartTime: EditText
    private lateinit var etEndTime: EditText
    private lateinit var btnSaveClass: Button
    private lateinit var spinnerClasses: Spinner
    private lateinit var lvStudents: ListView

    private val classesList = mutableListOf<String>()
    private lateinit var classAdapter: ArrayAdapter<String>
    private val studentsList = mutableListOf<String>()
    private lateinit var studentAdapter: ArrayAdapter<String>

    private val LOCATION_PERMISSION_REQUEST = 100
    private val DEFAULT_RADIUS = 50.0 // meters

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_teacher_dashboard)

        db = FirebaseFirestore.getInstance()
        auth = FirebaseAuth.getInstance()
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)
        geofencingClient = LocationServices.getGeofencingClient(this)

        // Initialize views
        tvWelcomeTeacher = findViewById(R.id.tvWelcomeTeacher)
        etClassName = findViewById(R.id.etClassName)
        etStartTime = findViewById(R.id.etStartTime)
        etEndTime = findViewById(R.id.etEndTime)
        btnSaveClass = findViewById(R.id.btnSaveClass)
        spinnerClasses = findViewById(R.id.spinnerClasses)
        lvStudents = findViewById(R.id.lvStudents)

        // Spinner for classes
        classAdapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, classesList)
        classAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spinnerClasses.adapter = classAdapter

        // ListView for students
        studentAdapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, studentsList)
        lvStudents.adapter = studentAdapter

        val userId = auth.currentUser?.uid ?: return

        // Load teacher name
        db.collection("users").document(userId).get()
            .addOnSuccessListener { doc ->
                val name = doc.getString("name") ?: "Teacher"
                tvWelcomeTeacher.text = "Welcome, $name!"
            }

        // Time pickers
        etStartTime.setOnClickListener { pickTime(etStartTime) }
        etEndTime.setOnClickListener { pickTime(etEndTime) }

        // Save class and create geofence
        btnSaveClass.setOnClickListener { saveClassWithLocation(userId) }

        // Load classes for dropdown
        loadClasses(userId)

        // On class selection
        spinnerClasses.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: android.view.View?, position: Int, id: Long) {
                val className = classesList[position]
                loadStudentsForClass(className)
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
    }

    private fun pickTime(target: EditText) {
        val calendar = Calendar.getInstance()
        android.app.TimePickerDialog(
            this,
            { _, hourOfDay, minute ->
                target.setText(String.format("%02d:%02d", hourOfDay, minute))
            },
            calendar.get(Calendar.HOUR_OF_DAY),
            calendar.get(Calendar.MINUTE),
            true
        ).show()
    }

    private fun saveClassWithLocation(userId: String) {
        val className = etClassName.text.toString()
        val startTime = etStartTime.text.toString()
        val endTime = etEndTime.text.toString()

        if (className.isEmpty() || startTime.isEmpty() || endTime.isEmpty()) {
            Toast.makeText(this, "Fill all details", Toast.LENGTH_SHORT).show()
            return
        }

        // Check location permission
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.ACCESS_FINE_LOCATION), LOCATION_PERMISSION_REQUEST)
            return
        }

        // Get teacher's current location
        fusedLocationClient.lastLocation.addOnSuccessListener { location: Location? ->
            if (location != null) {
                val lat = location.latitude
                val lng = location.longitude

                val classData = hashMapOf(
                    "teacherId" to userId,
                    "className" to className,
                    "latitude" to lat,
                    "longitude" to lng,
                    "radius" to DEFAULT_RADIUS,
                    "startTime" to startTime,
                    "endTime" to endTime
                )

                db.collection("classes").document(className).set(classData)
                    .addOnSuccessListener {
                        Toast.makeText(this, "Class saved with location!", Toast.LENGTH_SHORT).show()
                        if (!classesList.contains(className)) {
                            classesList.add(className)
                            classAdapter.notifyDataSetChanged()
                        }

                        // Create geofence at teacher location
                        val geofence = Geofence.Builder()
                            .setRequestId(className)
                            .setCircularRegion(lat, lng, DEFAULT_RADIUS.toFloat())
                            .setExpirationDuration(Geofence.NEVER_EXPIRE)
                            .setTransitionTypes(Geofence.GEOFENCE_TRANSITION_ENTER or Geofence.GEOFENCE_TRANSITION_EXIT)
                            .build()

                        GeofenceHelper.addGeofences(this, geofencingClient, listOf(geofence))
                    }
                    .addOnFailureListener {
                        Toast.makeText(this, "Failed to save class", Toast.LENGTH_SHORT).show()
                    }

            } else {
                Toast.makeText(this, "Unable to get current location", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun loadClasses(userId: String) {
        db.collection("classes").whereEqualTo("teacherId", userId)
            .get()
            .addOnSuccessListener { result ->
                classesList.clear()
                for (doc in result) {
                    val className = doc.getString("className") ?: continue
                    classesList.add(className)
                }
                classAdapter.notifyDataSetChanged()
            }
    }

    private fun loadStudentsForClass(className: String) {
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        studentsList.clear()
        studentAdapter.notifyDataSetChanged()

        db.collection("attendance").document(className).collection(today)
            .get()
            .addOnSuccessListener { result ->
                if (result.isEmpty) {
                    studentsList.add("No attendance data for today")
                    studentAdapter.notifyDataSetChanged()
                    return@addOnSuccessListener
                }

                for (doc in result) {
                    val studentId = doc.getString("studentId") ?: continue
                    val status = doc.getString("status") ?: "Absent"
                    val entryTime = doc.getTimestamp("entryTimestamp")?.toDate()?.let {
                        SimpleDateFormat("HH:mm", Locale.getDefault()).format(it)
                    } ?: "--:--"
                    val exitTime = doc.getTimestamp("exitTimestamp")?.toDate()?.let {
                        SimpleDateFormat("HH:mm", Locale.getDefault()).format(it)
                    } ?: "--:--"

                    db.collection("users").document(studentId).get()
                        .addOnSuccessListener { studentDoc ->
                            val studentName = studentDoc.getString("name") ?: studentId
                            val displayText = "$studentName – $status (In: $entryTime, Out: $exitTime)"
                            studentsList.add(displayText)
                            studentAdapter.notifyDataSetChanged()
                        }
                }
            }
            .addOnFailureListener { e ->
                Toast.makeText(this, "Failed to load attendance: ${e.message}", Toast.LENGTH_SHORT).show()
            }
    }
}
