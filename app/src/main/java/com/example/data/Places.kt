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

/** Curated Mönchengladbach streets, districts, landmarks, and regional airports (DUS, NRN, CGN, EIN, MGL). */
val PLACES: List<Place> = listOf(
    // Nearby airports
    Place(id = "dus", name = "Flughafen Düsseldorf (DUS)", area = "Terminal A–C, Düsseldorf", lat = 51.2895, lng = 6.7668, icon = PlaceIcon.FLIGHT, hub = true),
    Place(id = "nrn", name = "Flughafen Weeze (NRN)", area = "Flughafen-Ring, Weeze", lat = 51.6024, lng = 6.1422, icon = PlaceIcon.FLIGHT, hub = true),
    Place(id = "cgn", name = "Flughafen Köln/Bonn (CGN)", area = "Terminal 1 & 2, Köln", lat = 50.8659, lng = 7.1427, icon = PlaceIcon.FLIGHT, hub = true),
    Place(id = "ein", name = "Eindhoven Airport (EIN)", area = "Luchthavenweg, Niederlande", lat = 51.4501, lng = 5.3745, icon = PlaceIcon.FLIGHT, hub = true),
    Place(id = "mgl", name = "Flughafen Mönchengladbach (MGL)", area = "Flughafenstraße 95, Neuwerk", lat = 51.2303, lng = 6.5045, icon = PlaceIcon.FLIGHT),
    // Stations & landmarks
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
    Place(id = "bunter_garten", name = "Bunter Garten", area = "Bettrather Straße, Stadtmitte", lat = 51.2026, lng = 6.4375, icon = PlaceIcon.PIN),
    Place(id = "hs_niederrhein", name = "Hochschule Niederrhein", area = "Webschulstraße, Rheydt", lat = 51.1763, lng = 6.4443, icon = PlaceIcon.PIN),
    // Major Mönchengladbach streets & squares
    Place(id = "st_hindenburg", name = "Hindenburgstraße", area = "41061 Stadtmitte, Mönchengladbach", lat = 51.1943, lng = 6.4368, icon = PlaceIcon.PIN),
    Place(id = "st_bismarck", name = "Bismarckstraße", area = "41061 Stadtmitte, Mönchengladbach", lat = 51.1949, lng = 6.4423, icon = PlaceIcon.PIN),
    Place(id = "st_kaiser", name = "Kaiserstraße", area = "41061 Stadtmitte, Mönchengladbach", lat = 51.1977, lng = 6.4393, icon = PlaceIcon.PIN),
    Place(id = "st_viersener", name = "Viersener Straße", area = "41061 Stadtmitte / Windberg", lat = 51.2010, lng = 6.4282, icon = PlaceIcon.PIN),
    Place(id = "st_krefelder", name = "Krefelder Straße", area = "41063 Neuwerk / Lürrip", lat = 51.2055, lng = 6.4622, icon = PlaceIcon.PIN),
    Place(id = "st_luerriper", name = "Lürriper Straße", area = "41065 Lürrip, Mönchengladbach", lat = 51.1950, lng = 6.4609, icon = PlaceIcon.PIN),
    Place(id = "st_aachener", name = "Aachener Straße", area = "41061 Westend / Holt", lat = 51.1866, lng = 6.4165, icon = PlaceIcon.PIN),
    Place(id = "st_roermonder", name = "Roermonder Straße", area = "41068 Waldhausen / Venn", lat = 51.1986, lng = 6.4044, icon = PlaceIcon.PIN),
    Place(id = "st_waldhausener", name = "Waldhausener Straße", area = "41061 Altstadt / Waldhausen", lat = 51.1961, lng = 6.4252, icon = PlaceIcon.PIN),
    Place(id = "st_dahlener", name = "Dahlener Straße", area = "41239 Dahl / Rheydt", lat = 51.1743, lng = 6.4240, icon = PlaceIcon.PIN),
    Place(id = "st_rheydter", name = "Rheydter Straße", area = "41065 Stadtmitte / Dahl", lat = 51.1815, lng = 6.4408, icon = PlaceIcon.PIN),
    Place(id = "st_odenkirchener", name = "Odenkirchener Straße", area = "41236 Rheydt / Odenkirchen", lat = 51.1586, lng = 6.4495, icon = PlaceIcon.PIN),
    Place(id = "st_friedrich_ebert", name = "Friedrich-Ebert-Straße", area = "41236 Rheydt, Mönchengladbach", lat = 51.1695, lng = 6.4460, icon = PlaceIcon.PIN),
    Place(id = "st_haupt_ry", name = "Hauptstraße", area = "41236 Rheydt, Mönchengladbach", lat = 51.1666, lng = 6.4472, icon = PlaceIcon.PIN),
    Place(id = "st_markt_ry", name = "Marktstraße", area = "41236 Rheydt, Mönchengladbach", lat = 51.1670, lng = 6.4450, icon = PlaceIcon.PIN),
    Place(id = "st_kapuzinerplatz", name = "Kapuzinerplatz", area = "41061 Stadtmitte, Mönchengladbach", lat = 51.1930, lng = 6.4322, icon = PlaceIcon.PIN),
    Place(id = "st_sonnenhaus", name = "Sonnenhausplatz", area = "41061 Stadtmitte, Mönchengladbach", lat = 51.1920, lng = 6.4354, icon = PlaceIcon.PIN),
    Place(id = "st_geroplatz", name = "Geroplatz", area = "41061 Stadtmitte, Mönchengladbach", lat = 51.1897, lng = 6.4293, icon = PlaceIcon.PIN),
    Place(id = "st_europaplatz", name = "Europaplatz", area = "41061 Stadtmitte, Mönchengladbach", lat = 51.1965, lng = 6.4454, icon = PlaceIcon.PIN),
    Place(id = "st_kaldenkirchener", name = "Kaldenkirchener Straße", area = "41063 Eicken, Mönchengladbach", lat = 51.2091, lng = 6.4484, icon = PlaceIcon.PIN),
    Place(id = "st_koelner", name = "Kölner Straße", area = "41199 Odenkirchen, Mönchengladbach", lat = 51.1380, lng = 6.4628, icon = PlaceIcon.PIN),
    Place(id = "st_korschenbroicher", name = "Korschenbroicher Straße", area = "41065 Lürrip, Mönchengladbach", lat = 51.1945, lng = 6.4730, icon = PlaceIcon.PIN),
    Place(id = "st_giessenkirchen", name = "Konstantinstraße", area = "41238 Giesenkirchen, Mönchengladbach", lat = 51.1588, lng = 6.4930, icon = PlaceIcon.PIN),
    Place(id = "st_wickrath", name = "Trompeterallee", area = "41189 Wickrath, Mönchengladbach", lat = 51.1355, lng = 6.4162, icon = PlaceIcon.PIN),
    Place(id = "st_hardt", name = "Vorster Straße", area = "41169 Hardt, Mönchengladbach", lat = 51.2041, lng = 6.3578, icon = PlaceIcon.PIN),
    Place(id = "st_neuwerk", name = "Dünner Straße", area = "41066 Neuwerk, Mönchengladbach", lat = 51.2216, lng = 6.4763, icon = PlaceIcon.PIN),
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
