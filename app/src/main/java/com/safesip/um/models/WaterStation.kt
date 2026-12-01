package com.safesip.um.models

data class WaterStation(
    val id: String,
    val name: String,
    val category: String,
    val status: String, // "Working", "Low Pressure", "Out of Order"
    val lat: Double,
    val lng: Double
)
