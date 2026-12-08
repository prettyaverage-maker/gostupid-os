package com.gostupid.launcher

import com.gostupid.launcher.maps.GoogleClient
import com.gostupid.launcher.maps.LatLng
import com.gostupid.launcher.maps.Suggestion
import com.gostupid.launcher.maps.TransitKind
import com.gostupid.launcher.maps.Turn
import com.gostupid.launcher.maps.distanceMeters
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Google's own answers, recorded on 2026-12-08 for central Sydney to Manly, read by the same code the
 * launcher uses. The other Google tests use answers written by hand; these are the real shape.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GoogleRealAnswersTest {
    private val sydney = LatLng(-33.8688, 151.2093)
    private val manly = LatLng(-33.7969, 151.2880)
    private fun answer(name: String) = JSONObject(javaClass.classLoader!!.getResource("google/$name.json")!!.readText())

    @Test
    fun suggestions() {
        val found = GoogleClient.parseAutocomplete(answer("autocomplete"))
        assertTrue(found.isNotEmpty())
        val places = found.filterIsInstance<Suggestion.Result>().map { it.place }
        assertTrue(places.any { it.title.contains("Opera") })
        places.forEach { assertTrue(it.id!!.startsWith(GoogleClient.PREFIX)); assertTrue(it.title.isNotBlank()) }
    }

    @Test
    fun placesNearby() {
        val found = GoogleClient.parsePlaces(answer("places"), sydney)
        assertTrue(found.size >= 5)
        assertEquals("nearest first", found.map { it.distanceMeters }.sortedBy { it }, found.map { it.distanceMeters })
        found.forEach {
            assertTrue(it.title.isNotBlank() && it.address.isNotBlank())
            assertTrue("in Sydney", distanceMeters(sydney, it.position) < 60_000)
        }
        assertTrue(found.any { it.category != null })
    }

    @Test
    fun aPlacesDetails() {
        val details = GoogleClient.parseDetails(answer("details"))
        assertEquals("1300 764 849", details.phone)
        assertEquals("https://www.sydneyoperahouse.com/", details.website)
        assertEquals(listOf("Performing Arts Theater"), details.categories)
    }

    @Test
    fun drivingRoutes() {
        val routes = GoogleClient.parseRoutes(answer("routes"))
        assertEquals(3, routes.size)
        routes.forEach { r ->
            assertTrue("a sensible drive: ${r.durationSeconds}s ${r.lengthMeters}m", r.durationSeconds in 600..5400 && r.lengthMeters in 10_000..40_000)
            assertNotNull(r.via)
            assertTrue(r.path.size > 50)
            assertTrue("starts where asked", distanceMeters(sydney, r.path.first()) < 400)
            assertTrue("ends where asked", distanceMeters(manly, r.path.last()) < 400)
            // The line is one piece: no gap where two steps were joined.
            r.path.zipWithNext().forEach { (a, b) -> assertTrue(distanceMeters(a, b) < 1500) }
            assertTrue(r.steps.size > 5 && r.steps.all { it.instruction.isNotBlank() })
            // Every turn sits on the line, in order, and the last one is arriving.
            assertEquals(r.maneuvers.map { it.pathIndex }.sorted(), r.maneuvers.map { it.pathIndex })
            assertTrue(r.maneuvers.all { it.pathIndex in r.path.indices })
            assertEquals(Turn.Arrive, r.maneuvers.last().turn)
            assertEquals(r.path.lastIndex, r.maneuvers.last().pathIndex)
            assertTrue("real turns were recognised", r.maneuvers.count { it.turn == Turn.Left || it.turn == Turn.Right } >= 2)
        }
    }

    @Test
    fun publicTransport() {
        val now = 1_796_730_000_000L
        val options = GoogleClient.parseTransit(answer("transit"), now)
        assertTrue(options.isNotEmpty())
        options.forEach { o ->
            val rides = o.legs.filter { !it.walking }
            assertTrue("something to ride", rides.isNotEmpty())
            rides.forEach { leg ->
                assertTrue("a named line: $leg", !leg.line.isNullOrBlank())
                assertTrue(leg.kind != TransitKind.Walk && leg.from.isNotBlank() && leg.to.isNotBlank())
                assertTrue(leg.arrive > leg.depart)
            }
            assertTrue(o.arrive > o.depart)
            assertTrue("under three hours", o.durationSeconds in 600..10_800)
            // One leg after another, never overlapping.
            o.legs.zipWithNext().forEach { (a, b) -> assertTrue("${a.arrive} then ${b.depart}", b.depart >= a.arrive - 60_000) }
            assertTrue(o.path.size > 10)
        }
        // Sydney to Manly: a bus or a ferry is in there somewhere, recognised as such.
        assertTrue(options.flatMap { it.legs }.any { it.kind == TransitKind.Bus || it.kind == TransitKind.Ferry })
    }
}
