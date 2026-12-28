package com.example.data.mapbox

import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sinh
import kotlin.math.sqrt
import kotlin.math.tan

/** Pure Web Mercator math for 512px Mapbox Static Tiles and route interpolation. */
object MapboxMath {
    const val MIN_ZOOM = 9.0
    const val MAX_ZOOM = 17.5

    fun clampLat(lat: Double): Double = lat.coerceIn(-85.05112878, 85.05112878)

    fun wrapLng(lng: Double): Double {
        var x = lng
        while (x < -180.0) x += 360.0
        while (x > 180.0) x -= 360.0
        return x
    }

    /** Normalized world coordinates in [0, 1]. */
    fun latLngToWorld(lat: Double, lng: Double): Pair<Double, Double> {
        val safeLat = clampLat(lat)
        val x = (wrapLng(lng) + 180.0) / 360.0
        val latRad = safeLat * PI / 180.0
        val y = (1.0 - ln(tan(latRad) + 1.0 / cos(latRad)) / PI) / 2.0
        return x to y
    }

    fun worldToLatLng(worldX: Double, worldY: Double): GeoPoint {
        val lng = wrapLng(worldX * 360.0 - 180.0)
        val n = PI - 2.0 * PI * worldY.coerceIn(0.0, 1.0)
        val lat = 180.0 / PI * atan(sinh(n))
        return GeoPoint(lat = lat, lng = lng)
    }

    fun worldSizePx(zoom: Double, tileSize: Int = MapboxConfig.TILE_SIZE_PX): Double {
        return tileSize.toDouble() * 2.0.pow(zoom)
    }

    fun tileCountForZoom(z: Int): Int = 1 shl z.coerceIn(0, 22)

    fun wrapTileX(x: Int, z: Int): Int {
        val count = tileCountForZoom(z)
        return ((x % count) + count) % count
    }

    fun latLngToTile(lat: Double, lng: Double, z: Int): Pair<Int, Int> {
        val (wx, wy) = latLngToWorld(lat, lng)
        val count = tileCountForZoom(z)
        val tx = floor(wx * count).toInt().coerceIn(0, count - 1)
        val ty = floor(wy * count).toInt().coerceIn(0, count - 1)
        return tx to ty
    }

    /**
     * Computes center and zoom level to comfortably frame all points inside the viewport.
     */
    fun fitBounds(
        points: List<GeoPoint>,
        viewportWidthPx: Float,
        viewportHeightPx: Float,
        paddingFactor: Double = 0.62,
        tileSize: Int = MapboxConfig.TILE_SIZE_PX,
    ): Pair<GeoPoint, Double> {
        if (points.isEmpty()) return GeoPoint(52.5296, 13.4014) to 13.5
        if (points.size == 1) return points.first() to 14.0

        var minX = Double.MAX_VALUE
        var maxX = -Double.MAX_VALUE
        var minY = Double.MAX_VALUE
        var maxY = -Double.MAX_VALUE
        for (pt in points) {
            val (wx, wy) = latLngToWorld(pt.lat, pt.lng)
            if (wx < minX) minX = wx
            if (wx > maxX) maxX = wx
            if (wy < minY) minY = wy
            if (wy > maxY) maxY = wy
        }

        val center = worldToLatLng((minX + maxX) / 2.0, (minY + maxY) / 2.0)
        val spanX = (maxX - minX).coerceAtLeast(1e-6)
        val spanY = (maxY - minY).coerceAtLeast(1e-6)

        val availW = (viewportWidthPx * paddingFactor).coerceAtLeast(120.0)
        val availH = (viewportHeightPx * paddingFactor).coerceAtLeast(100.0)

        val zoomX = ln(availW / (spanX * tileSize)) / ln(2.0)
        val zoomY = ln(availH / (spanY * tileSize)) / ln(2.0)
        val zoom = minOf(zoomX, zoomY).coerceIn(MIN_ZOOM, 15.2)
        return center to zoom
    }

    /** Linearly interpolates a GeoPoint along a polyline at progress in [0, 1]. */
    fun interpolateAlongRoute(points: List<GeoPoint>, progress: Float): GeoPoint {
        if (points.isEmpty()) return GeoPoint(52.5296, 13.4014)
        if (points.size == 1) return points.first()
        val p = progress.coerceIn(0f, 1f).toDouble()

        val segLengths = DoubleArray(points.size - 1)
        var total = 0.0
        for (i in 0 until points.size - 1) {
            val dLat = points[i + 1].lat - points[i].lat
            val dLng = points[i + 1].lng - points[i].lng
            val len = sqrt(dLat * dLat + dLng * dLng)
            segLengths[i] = len
            total += len
        }
        if (total <= 1e-12) return points.first()

        val target = p * total
        var acc = 0.0
        for (i in segLengths.indices) {
            val seg = segLengths[i]
            if (acc + seg >= target || i == segLengths.lastIndex) {
                val local = if (seg > 1e-12) ((target - acc) / seg).coerceIn(0.0, 1.0) else 0.0
                val a = points[i]
                val b = points[i + 1]
                return GeoPoint(
                    lat = a.lat + (b.lat - a.lat) * local,
                    lng = a.lng + (b.lng - a.lng) * local,
                )
            }
            acc += seg
        }
        return points.last()
    }

    fun metersToRoundedKm(meters: Double): Double {
        return (meters / 100.0).roundToInt() / 10.0
    }

    fun secondsToMinutes(seconds: Double): Int {
        return (seconds / 60.0).roundToInt().coerceAtLeast(1)
    }

    /** Forward compass bearing in degrees [0, 360) from [from] to [to] for marker heading. */
    fun bearingDegrees(from: GeoPoint, to: GeoPoint): Float {
        val lat1 = from.lat * PI / 180.0
        val lat2 = to.lat * PI / 180.0
        val dLng = (to.lng - from.lng) * PI / 180.0
        val y = kotlin.math.sin(dLng) * cos(lat2)
        val x = cos(lat1) * kotlin.math.sin(lat2) -
            kotlin.math.sin(lat1) * cos(lat2) * cos(dLng)
        val deg = kotlin.math.atan2(y, x) * 180.0 / PI
        return ((deg + 360.0) % 360.0).toFloat()
    }
}
