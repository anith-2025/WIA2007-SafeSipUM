package com.safesip.um

import com.safesip.um.models.WaterStation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StationFilterTest {

    private val sampleStations = listOf(
        WaterStation("1", "FSKTM Block A", "Faculty", "Working", 3.1282, 101.6506),
        WaterStation("2", "Main Library", "Library", "Working", 3.1205, 101.6532),
        WaterStation("3", "KK12 Residential", "Residential College", "Low Pressure", 3.1235, 101.6480),
        WaterStation("4", "DTC", "Event Hall", "Out of Order", 3.1190, 101.6510)
    )

    @Test
    fun testFilterByStatusWorking() {
        val workingStations = sampleStations.filter { it.status == "Working" }
        assertEquals(2, workingStations.size)
        assertTrue(workingStations.all { it.status == "Working" })
    }

    @Test
    fun testFilterByStatusLowPressure() {
        val lpStations = sampleStations.filter { it.status == "Low Pressure" }
        assertEquals(1, lpStations.size)
        assertEquals("KK12 Residential", lpStations[0].name)
    }

    @Test
    fun testFilterByStatusOutOfOrder() {
        val oooStations = sampleStations.filter { it.status == "Out of Order" }
        assertEquals(1, oooStations.size)
        assertEquals("DTC", oooStations[0].name)
    }

    @Test
    fun testFilterByCategoryFaculty() {
        val facultyStations = sampleStations.filter { it.category == "Faculty" }
        assertEquals(1, facultyStations.size)
        assertEquals("FSKTM Block A", facultyStations[0].name)
    }

    @Test
    fun testCampusBoundaryCoordinates() {
        val minLat = 3.1120
        val maxLat = 3.1330
        val minLng = 101.6450
        val maxLng = 101.6630

        val campusPoints = listOf(
            Pair(3.1209, 101.6538), // Center
            Pair(3.1282, 101.6506), // FSKTM
            Pair(3.1205, 101.6532), // Library
            Pair(3.1235, 101.6480)  // KK12
        )

        for ((lat, lng) in campusPoints) {
            assertTrue("Lat $lat should be within bounds", lat in minLat..maxLat)
            assertTrue("Lng $lng should be within bounds", lng in minLng..maxLng)
        }
    }
}
