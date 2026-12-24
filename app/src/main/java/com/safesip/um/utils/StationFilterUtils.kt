package com.safesip.um.utils

import com.safesip.um.models.WaterStation

object StationFilterUtils {

    const val UM_MIN_LAT = 3.1120
    const val UM_MAX_LAT = 3.1330
    const val UM_MIN_LNG = 101.6450
    const val UM_MAX_LNG = 101.6630

    fun isWithinCampusBounds(lat: Double, lng: Double): Boolean {
        return lat in UM_MIN_LAT..UM_MAX_LAT && lng in UM_MIN_LNG..UM_MAX_LNG
    }

    fun filterStations(
        stations: List<WaterStation>,
        query: String,
        workingChecked: Boolean,
        lowPressureChecked: Boolean,
        outOfOrderChecked: Boolean
    ): List<WaterStation> {
        val trimmedQuery = query.trim().lowercase()
        val anyChipChecked = workingChecked || lowPressureChecked || outOfOrderChecked

        return stations.filter { station ->
            val matchesQuery = trimmedQuery.isEmpty() ||
                station.name.lowercase().contains(trimmedQuery) ||
                station.category.lowercase().contains(trimmedQuery) ||
                station.status.lowercase().contains(trimmedQuery) ||
                station.id.lowercase().contains(trimmedQuery)

            val matchesStatus = if (!anyChipChecked) {
                true
            } else {
                when (station.status) {
                    "Working" -> workingChecked
                    "Low Pressure" -> lowPressureChecked
                    "Out of Order" -> outOfOrderChecked
                    else -> false
                }
            }

            matchesQuery && matchesStatus
        }
    }
}
