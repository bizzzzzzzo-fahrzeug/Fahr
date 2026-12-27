package com.example.data

import com.example.data.mapbox.StoredPlace
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

enum class PlaceIcon {
    TRAM,
    FLIGHT,
    PIN,
}

data class Place(
    val id: String,
    val name: String,
    val area: String,
    val lat: Double,
    val lng: Double,
    val icon: PlaceIcon,
    val hub: Boolean = false,
) {
    fun toStored(): StoredPlace = StoredPlace(
        id = id,
        name = name,
        area = area,
        lat = lat,
        lng = lng,
        iconName = icon.name,
    )
}

fun StoredPlace.toPlace(): Place = Place(
    id = id,
    name = name,
    area = area,
    lat = lat,
    lng = lng,
    icon = PlaceIcon.entries.firstOrNull { it.name == iconName } ?: PlaceIcon.PIN,
    hub = false,
)

/** Default launch pickup in Mönchengladbach. */
val PICKUP = Place(
    id = "mg_hbf",
    name = "Mönchengladbach Hbf",
    area = "Europaplatz, Stadtmitte",
    lat = 51.1965,
    lng = 6.4461,
    icon = PlaceIcon.TRAM,
)

/** Curated Mönchengladbach launch hubs and regional airports (DUS, NRN, CGN, EIN). */
val PLACES: List<Place> = listOf(
    Place(id = "dus", name = "Flughafen Düsseldorf (DUS)", area = "Terminal A–C, Düsseldorf", lat = 51.2895, lng = 6.7668, icon = PlaceIcon.FLIGHT, hub = true),
    Place(id = "nrn", name = "Flughafen Weeze (NRN)", area = "Flughafen-Ring, Weeze", lat = 51.6024, lng = 6.1422, icon = PlaceIcon.FLIGHT, hub = true),
    Place(id = "cgn", name = "Flughafen Köln/Bonn (CGN)", area = "Terminal 1 & 2, Köln", lat = 50.8659, lng = 7.1427, icon = PlaceIcon.FLIGHT, hub = true),
    Place(id = "ein", name = "Eindhoven Airport (EIN)", area = "Luchthavenweg, Niederlande", lat = 51.4501, lng = 5.3745, icon = PlaceIcon.FLIGHT, hub = true),
    Place(id = "mg_hbf", name = "Mönchengladbach Hbf", area = "Europaplatz, Stadtmitte", lat = 51.1965, lng = 6.4461, icon = PlaceIcon.TRAM, hub = true),
    Place(id = "ry_hbf", name = "Rheydt Hbf", area = "Bahnhofstraße, Rheydt", lat = 51.1704, lng = 6.4426, icon = PlaceIcon.TRAM, hub = true),
    Place(id = "bpark", name = "BORUSSIA-PARK", area = "Hennes-Weisweiler-Allee, Nordpark", lat = 51.1746, lng = 6.3854, icon = PlaceIcon.PIN, hub = true),
    Place(id = "alter_markt", name = "Alter Markt", area = "Altstadt, Stadtmitte", lat = 51.1942, lng = 6.4307, icon = PlaceIcon.PIN),
    Place(id = "minto", name = "Minto", area = "Am Minto 3, Stadtmitte", lat = 51.1927, lng = 6.4342, icon = PlaceIcon.PIN),
    Place(id = "theater", name = "Theater Mönchengladbach", area = "Odenkirchener Str., Rheydt", lat = 51.1684, lng = 6.4487, icon = PlaceIcon.PIN),
    Place(id = "kliniken", name = "Kliniken Maria Hilf", area = "Viersener Straße, Windberg", lat = 51.2016, lng = 6.4257, icon = PlaceIcon.PIN),
    Place(id = "elisabeth", name = "Elisabeth-Krankenhaus", area = "Hubertusstraße, Rheydt", lat = 51.1642, lng = 6.4421, icon = PlaceIcon.PIN),
    Place(id = "schloss_rheydt", name = "Schloss Rheydt", area = "Schlossstraße, Rheydt", lat = 51.1839, lng = 6.4801, icon = PlaceIcon.PIN),
    Place(id = "nordpark", name = "SparkassenPark", area = "Am Nordpark, Nordpark", lat = 51.1726, lng = 6.3897, icon = PlaceIcon.PIN),
)

val HUBS: List<Place> = PLACES.filter { it.hub }

fun placeById(id: String?, savedPlaces: List<StoredPlace> = emptyList()): Place? {
    if (id == null) return null
    return PLACES.find { it.id == id } ?: savedPlaces.find { it.id == id }?.toPlace()
}

/** Straight-line Haversine distance in km. */
fun straightKm(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
    val rad = PI / 180.0
    val dLat = (lat2 - lat1) * rad
    val dLng = (lng2 - lng1) * rad
    val h = sin(dLat / 2.0).pow(2) +
        cos(lat1 * rad) * cos(lat2 * rad) * sin(dLng / 2.0).pow(2)
    return 2.0 * 6371.0 * asin(sqrt(h.coerceIn(0.0, 1.0)))
}

/** Road distance in km: straight line stretched by a city/regional detour factor, to one decimal. */
fun roadKm(a: Place, b: Place): Double {
    val straight = straightKm(a.lat, a.lng, b.lat, b.lng)
    val factor = if (straight > 20.0) 1.25 else 1.35
    return (straight * factor * 10.0).roundToInt() / 10.0
}
