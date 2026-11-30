package com.example

import com.example.data.LatLngPoint
import com.example.service.TripDetector
import org.junit.Assert.*
import org.junit.Test

// AI draft: human reviewer/date pending.
class TripAccuracyTest {
    private fun detector() = TripDetector(5, {}, {}, {}, {})
    private fun point(lat: Double, time: Long, accuracy: Float = 5f, speed: Float = 25f) =
        LatLngPoint(lat, -79.0, time, speed, accuracy)

    @Test fun poorAccuracyCannotStartOrInflateTrip() {
        val d = detector()
        d.processPoint(point(43.0, 1000, 100f))
        assertNull(d.currentTrip)
        d.processPoint(point(43.0, 2000))
        d.processPoint(point(43.001, 5000))
        val trip = requireNotNull(d.currentTrip)
        val before = trip.distanceKm
        val anchor = trip.lastPoint
        d.processPoint(point(43.01, 8000, 51f))
        assertEquals(before, trip.distanceKm, 0.0)
        assertEquals(anchor, trip.lastPoint)
        d.processPoint(point(43.002, 11000))
        assertEquals(0.2224, trip.distanceKm, 0.003)
    }

    @Test fun teleportDoesNotReplaceAnchor() {
        val d = detector()
        d.processPoint(point(43.0, 1000))
        d.processPoint(point(43.001, 4000))
        val trip = requireNotNull(d.currentTrip)
        val anchor = trip.lastPoint
        d.processPoint(point(44.0, 7000))
        assertEquals(anchor, trip.lastPoint)
        d.processPoint(point(43.002, 10000))
        assertEquals(0.2224, trip.distanceKm, 0.003)
    }

    @Test fun smallSlowStepsAccumulateInsteadOfMovingAnchor() {
        val d = detector()
        d.startManualRecording()
        val t = System.currentTimeMillis() + 1000
        repeat(20) { i -> d.processPoint(point(43.0 + i * 0.00002, t + i * 3000, speed = 3f)) }
        assertTrue(requireNotNull(d.currentTrip).distanceKm > 0.03)
    }
}
