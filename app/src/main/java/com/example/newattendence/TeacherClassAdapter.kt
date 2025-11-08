package com.example.newattendence

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.google.firebase.firestore.FirebaseFirestore

class TeacherClassAdapter(private val classList: List<ClassModel>) :
    RecyclerView.Adapter<TeacherClassAdapter.ViewHolder>() {

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvSubject: TextView = view.findViewById(R.id.tvSubject)
        val tvTime: TextView = view.findViewById(R.id.tvTime)
        val tvAttendance: TextView = view.findViewById(R.id.tvAttendance)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_teacher_class, parent, false)
        return ViewHolder(view)
    }

    override fun getItemCount(): Int = classList.size

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val cls = classList[position]
        holder.tvSubject.text = cls.subject
        holder.tvTime.text = "${cls.startTime} - ${cls.endTime}"

        val db = FirebaseFirestore.getInstance()

        // Count present students
        db.collection("attendance")
            .whereEqualTo("classId", cls.id)
            .get()
            .addOnSuccessListener { snapshot ->
                var presentCount = 0
                for (doc in snapshot.documents) {
                    val status = doc.getString("status") ?: "Absent"
                    if (status == "Present") presentCount++
                }
                val total = snapshot.size()
                holder.tvAttendance.text = "Present: $presentCount / $total"
            }
            .addOnFailureListener {
                holder.tvAttendance.text = "Attendance: Error"
            }
    }
}
