package com.example.newattendence

data class ClassModel(
    val id: String,
    val subject: String,
    val startTime: String,
    val endTime: String,
    val lat: Double,
    val lng: Double,
    val radius: Float
)
