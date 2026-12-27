package com.example

import com.example.data.PlaceIcon
import com.example.data.mapbox.GeoPoint
import com.example.data.mapbox.MapboxMath
import com.example.data.mapbox.MapboxParsers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MapboxTest {
    @Test
    fun mercatorRoundTripPreservesBerlinCoordinates() {
        val lat = 52.5296
        val lng = 13.4014
        val (wx, wy) = MapboxMath.latLngToWorld(lat, lng)
        val decoded = MapboxMath.worldToLatLng(wx, wy)
        assertEquals(lat, decoded.lat, 1e-6)
        assertEquals(lng, decoded.lng, 1e-6)
    }

    @Test
    fun fitBoundsReturnsValidZoomAndCenterForBerlinTrip() {
        val rosi = GeoPoint(52.5296, 13.4014)
        val ber = GeoPoint(52.3667, 13.5033)
        val (center, zoom) = MapboxMath.fitBounds(listOf(rosi, ber), 1080f, 660f)
        assertTrue(center.lat in 52.36..52.53)
        assertTrue(center.lng in 13.40..13.51)
        assertTrue(zoom in MapboxMath.MIN_ZOOM..MapboxMath.MAX_ZOOM)
    }

    @Test
    fun interpolateAlongRouteReturnsMidpointAtHalfProgress() {
        val pts = listOf(
            GeoPoint(52.50, 13.40),
            GeoPoint(52.52, 13.40),
        )
        val mid = MapboxMath.interpolateAlongRoute(pts, 0.5f)
        assertEquals(52.51, mid.lat, 1e-6)
        assertEquals(13.40, mid.lng, 1e-6)
    }

    @Test
    fun parseDirectionsExtractsDistanceDurationAndPoints() {
        val json = """
            {
              "code": "Ok",
              "routes": [
                {
                  "distance": 3420.5,
                  "duration": 640.0,
                  "geometry": {
                    "type": "LineString",
                    "coordinates": [[13.4014, 52.5296], [13.3694, 52.5251]]
                  }
                }
              ]
            }
        """.trimIndent()
        val route = MapboxParsers.parseDirectionsJson(json, "hbf", GeoPoint(52.5296, 13.4014))
        assertNotNull(route)
        assertEquals(3.4, route!!.km, 0.01)
        assertEquals(11, route.minutes)
        assertEquals(2, route.points.size)
        assertEquals(52.5296, route.points[0].lat, 1e-6)
        assertEquals(13.4014, route.points[0].lng, 1e-6)
    }

    @Test
    fun parseGeocodingExtractsPlacesAndInfersIcons() {
        val json = """
            {
              "type": "FeatureCollection",
              "features": [
                {
                  "id": "1",
                  "geometry": { "type": "Point", "coordinates": [13.3694, 52.5251] },
                  "properties": {
                    "mapbox_id": "abc",
                    "feature_type": "poi",
                    "name": "Berlin Hauptbahnhof",
                    "place_formatted": "Europaplatz 1, 10557 Berlin, Deutschland"
                  }
                },
                {
                  "id": "2",
                  "geometry": { "type": "Point", "coordinates": [13.5033, 52.3667] },
                  "properties": {
                    "mapbox_id": "def",
                    "feature_type": "poi",
                    "name": "Flughafen Berlin Brandenburg",
                    "place_formatted": "12529 Schönefeld, Deutschland"
                  }
                }
              ]
            }
        """.trimIndent()
        val places = MapboxParsers.parseGeocodingJson(json)
        assertEquals(2, places.size)
        assertEquals("mb_abc", places[0].id)
        assertEquals(PlaceIcon.TRAM, places[0].icon)
        assertEquals(PlaceIcon.FLIGHT, places[1].icon)
    }
}
