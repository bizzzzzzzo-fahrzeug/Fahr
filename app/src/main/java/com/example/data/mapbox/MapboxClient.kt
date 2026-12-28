package com.example.data.mapbox

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import com.example.data.Lang
import com.example.data.PICKUP
import com.example.data.Place
import com.example.data.PlaceIcon
import com.example.data.straightKm
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

object MapboxParsers {
    private val json = Json { ignoreUnknownKeys = true }

    fun parseDirectionsJson(
        body: String,
        destId: String,
        pickup: GeoPoint,
    ): MapboxRoute? {
        return runCatching {
            val root = json.parseToJsonElement(body).jsonObject
            val routes = root["routes"]?.jsonArray ?: return null
            val first = routes.firstOrNull()?.jsonObject ?: return null
            val distanceMeters = first["distance"]?.jsonPrimitive?.doubleOrNull ?: return null
            val durationSeconds = first["duration"]?.jsonPrimitive?.doubleOrNull ?: return null
            val coords = first["geometry"]
                ?.jsonObject
                ?.get("coordinates")
                ?.jsonArray
                ?: return null

            val points = coords.mapNotNull { entry ->
                val pair = entry.jsonArray
                if (pair.size < 2) return@mapNotNull null
                val lng = pair[0].jsonPrimitive.doubleOrNull ?: return@mapNotNull null
                val lat = pair[1].jsonPrimitive.doubleOrNull ?: return@mapNotNull null
                GeoPoint(lat = lat, lng = lng)
            }
            if (points.size < 2) return null

            MapboxRoute(
                destId = destId,
                pickupLat = pickup.lat,
                pickupLng = pickup.lng,
                points = points,
                km = MapboxMath.metersToRoundedKm(distanceMeters),
                minutes = MapboxMath.secondsToMinutes(durationSeconds),
                fromMapbox = true,
            )
        }.getOrNull()
    }

    fun parseGeocodingJson(body: String): List<Place> {
        return runCatching {
            val root = json.parseToJsonElement(body).jsonObject
            val features = root["features"]?.jsonArray ?: return emptyList()
            features.mapNotNull { elem ->
                val obj = elem.jsonObject
                val props = obj["properties"]?.jsonObject ?: return@mapNotNull null
                val id = props["mapbox_id"]?.jsonPrimitive?.content ?: obj["id"]?.jsonPrimitive?.content ?: return@mapNotNull null
                val name = props["name"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val area = props["place_formatted"]?.jsonPrimitive?.content
                    ?.takeIf { it.isNotBlank() }
                    ?: props["full_address"]?.jsonPrimitive?.content.orEmpty()

                val coordsPair = obj["geometry"]?.jsonObject?.get("coordinates")?.jsonArray
                val propCoords = props["coordinates"]?.jsonObject
                val lng = coordsPair?.getOrNull(0)?.jsonPrimitive?.doubleOrNull
                    ?: propCoords?.get("longitude")?.jsonPrimitive?.doubleOrNull
                    ?: return@mapNotNull null
                val lat = coordsPair?.getOrNull(1)?.jsonPrimitive?.doubleOrNull
                    ?: propCoords?.get("latitude")?.jsonPrimitive?.doubleOrNull
                    ?: return@mapNotNull null

                val icon = inferPlaceIcon(name, props["feature_type"]?.jsonPrimitive?.content.orEmpty())
                Place(
                    id = "mb_$id",
                    name = name,
                    area = area.ifBlank { "Deutschland" },
                    lat = lat,
                    lng = lng,
                    icon = icon,
                    hub = false,
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun inferPlaceIcon(name: String, featureType: String): PlaceIcon {
        val lower = "$name $featureType".lowercase()
        return when {
            lower.contains("flughafen") || lower.contains("airport") -> PlaceIcon.FLIGHT
            lower.contains("bahnhof") || lower.contains("station") || lower.contains("s+u") || lower.contains("u-bahn") -> PlaceIcon.TRAM
            else -> PlaceIcon.PIN
        }
    }
}

class MapboxClient {
    private val tileCache = object : LruCache<String, Bitmap>(64) {}
    private val failedTiles = ConcurrentHashMap.newKeySet<String>()

    fun cachedTile(key: String): Bitmap? = tileCache.get(key)

    fun clearFailedTiles() {
        failedTiles.clear()
    }

    suspend fun fetchTile(z: Int, x: Int, y: Int, darkTheme: Boolean): Bitmap? = withContext(Dispatchers.IO) {
        if (!MapboxConfig.isConfigured) return@withContext null
        val safeX = MapboxMath.wrapTileX(x, z)
        val count = MapboxMath.tileCountForZoom(z)
        if (y !in 0 until count) return@withContext null

        val key = "${if (darkTheme) "d" else "l"}_${z}_${safeX}_$y"
        tileCache.get(key)?.let { return@withContext it }
        if (failedTiles.contains(key)) return@withContext null

        val url = MapboxConfig.tileUrl(z, safeX, y, darkTheme)
        val bitmap = runCatching {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 6_000
                readTimeout = 8_000
                requestMethod = "GET"
            }
            try {
                if (conn.responseCode in 200..299) {
                    conn.inputStream.use { stream -> BitmapFactory.decodeStream(stream) }
                } else {
                    null
                }
            } finally {
                conn.disconnect()
            }
        }.getOrNull()

        if (bitmap != null) {
            tileCache.put(key, bitmap)
        } else {
            failedTiles.add(key)
        }
        bitmap
    }

    suspend fun fetchDirections(
        destId: String,
        origin: GeoPoint,
        destination: GeoPoint,
    ): MapboxRoute? = withContext(Dispatchers.IO) {
        if (!MapboxConfig.isConfigured) return@withContext null
        val url = buildString {
            append("https://api.mapbox.com/directions/v5/mapbox/driving/")
            append("${origin.lng},${origin.lat};${destination.lng},${destination.lat}")
            append("?geometries=geojson&overview=full&access_token=")
            append(MapboxConfig.publicToken)
        }
        val body = httpGetText(url) ?: return@withContext null
        MapboxParsers.parseDirectionsJson(body = body, destId = destId, pickup = origin)
    }

    suspend fun searchPlaces(
        query: String,
        proximity: GeoPoint,
        lang: Lang,
    ): List<Place> = withContext(Dispatchers.IO) {
        if (!MapboxConfig.isConfigured) return@withContext emptyList()
        val trimmed = query.trim()
        if (trimmed.length < 2) return@withContext emptyList()

        // Always bias searches to Mönchengladbach when GPS is far outside the service area (e.g. remote testing).
        val distToMg = straightKm(proximity.lat, proximity.lng, PICKUP.lat, PICKUP.lng)
        val anchor = if (distToMg <= 150.0) proximity else GeoPoint(PICKUP.lat, PICKUP.lng)
        val encoded = URLEncoder.encode(trimmed, "UTF-8")
        val langCode = if (lang == Lang.DE) "de" else "en"

        // Covers Mönchengladbach plus DUS, NRN, CGN, EIN, and MGL airports.
        val regionalUrl = buildString {
            append("https://api.mapbox.com/search/geocode/v6/forward?q=")
            append(encoded)
            append("&autocomplete=true")
            append("&types=street,address,neighborhood,locality,place,postcode")
            append("&bbox=5.25,50.75,7.30,51.70")
            append("&proximity=${anchor.lng},${anchor.lat}")
            append("&country=DE,NL&language=$langCode&limit=10&access_token=")
            append(MapboxConfig.publicToken)
        }
        val regionalBody = httpGetText(regionalUrl)
        val regionalResults = regionalBody?.let { MapboxParsers.parseGeocodingJson(it) }.orEmpty()
        if (regionalResults.isNotEmpty()) {
            return@withContext regionalResults.distinctBy { it.id }
        }

        // Fallback across DE/NL biased to Mönchengladbach if nothing matched the local bounding box.
        val broadUrl = buildString {
            append("https://api.mapbox.com/search/geocode/v6/forward?q=")
            append(encoded)
            append("&autocomplete=true")
            append("&types=street,address,neighborhood,locality,place,postcode")
            append("&proximity=${PICKUP.lng},${PICKUP.lat}")
            append("&country=DE,NL&language=$langCode&limit=10&access_token=")
            append(MapboxConfig.publicToken)
        }
        val broadBody = httpGetText(broadUrl) ?: return@withContext emptyList()
        MapboxParsers.parseGeocodingJson(broadBody).distinctBy { it.id }
    }

    private fun httpGetText(url: String): String? {
        return runCatching {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 6_000
                readTimeout = 8_000
                requestMethod = "GET"
            }
            try {
                if (conn.responseCode in 200..299) {
                    conn.inputStream.bufferedReader().use { it.readText() }
                } else {
                    null
                }
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }
}
