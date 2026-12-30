package com.example.data

/**
 * Official German Taxiordnung rate table entry using base + per-km day/night pricing.
 * Selected dynamically by the admin via `/config/app_features.cityId`.
 */
data class CityTariff(
    val cityId: String,
    val displayName: String,
    val shortCode: String,
    val ordinanceLabel: String,
    val effectiveDateDe: String,
    val effectiveDateEn: String,
    val baseDayCents: Int,
    val baseNightCents: Int,
    val perKmDayCents: Int,
    val perKmNightCents: Int,
    val nightStartHour: Int = 22,
    val nightEndHour: Int = 6,
    val airportFlatRates: Map<String, Int> = emptyMap(),
    val hasTieredNote: Boolean = false,
) {
    fun isNightHour(hourOfDay: Int): Boolean =
        hourOfDay >= nightStartHour || hourOfDay < nightEndHour

    fun baseCents(nightTariff: Boolean): Int =
        if (nightTariff) baseNightCents else baseDayCents

    fun perKmCents(nightTariff: Boolean): Int =
        if (nightTariff) perKmNightCents else perKmDayCents

    fun effectiveDate(lang: Lang): String =
        if (lang == Lang.DE) effectiveDateDe else effectiveDateEn

    fun hasSeparateNightRate(): Boolean =
        baseDayCents != baseNightCents || perKmDayCents != perKmNightCents

    fun taxiSubtitle(lang: Lang): String =
        if (lang == Lang.DE) "Konzessioniertes Taxi · $ordinanceLabel" else "Licensed cab · $ordinanceLabel"

    fun summaryLine(lang: Lang): String {
        val baseText = if (baseDayCents == baseNightCents) {
            if (lang == Lang.DE) "${formatEuro(baseDayCents)} Grundpreis" else "${formatEuro(baseDayCents)} base"
        } else {
            if (lang == Lang.DE) {
                "${formatEuro(baseDayCents)} / ${formatEuro(baseNightCents)} Grundpreis"
            } else {
                "${formatEuro(baseDayCents)} / ${formatEuro(baseNightCents)} base"
            }
        }
        val kmText = if (perKmDayCents == perKmNightCents) {
            if (lang == Lang.DE) {
                "${formatEuro(perKmDayCents)}/km Tag & Nacht"
            } else {
                "${formatEuro(perKmDayCents)}/km day & night"
            }
        } else {
            if (lang == Lang.DE) {
                "${formatEuro(perKmDayCents)}/km Tag · ${formatEuro(perKmNightCents)}/km Nacht"
            } else {
                "${formatEuro(perKmDayCents)}/km day · ${formatEuro(perKmNightCents)}/km night"
            }
        }
        return "$baseText · $kmText"
    }

    fun airportCodesLabel(): String =
        airportFlatRates.keys.joinToString("/") { it.uppercase() }
}

val MOENCHENGLADBACH_TARIFF = CityTariff(
    cityId = "moenchengladbach",
    displayName = "Mönchengladbach",
    shortCode = "MG",
    ordinanceLabel = "MG Taxiordnung",
    effectiveDateDe = "ab 01.07.2024",
    effectiveDateEn = "from 1 Jul 2024",
    baseDayCents = 380,
    baseNightCents = 380,
    perKmDayCents = 240,
    perKmNightCents = 260,
    airportFlatRates = mapOf(
        "dus" to 8900,
        "nrn" to 14900,
        "cgn" to 15900,
        "ein" to 21900,
    ),
)

val CITY_TARIFFS: List<CityTariff> = listOf(
    MOENCHENGLADBACH_TARIFF,
    CityTariff(
        cityId = "duesseldorf",
        displayName = "Düsseldorf",
        shortCode = "D",
        ordinanceLabel = "Düsseldorfer Taxitarif",
        effectiveDateDe = "ab 01.05.2025",
        effectiveDateEn = "from 1 May 2025",
        baseDayCents = 500,
        baseNightCents = 500,
        perKmDayCents = 270,
        perKmNightCents = 270,
    ),
    CityTariff(
        cityId = "koeln",
        displayName = "Köln",
        shortCode = "K",
        ordinanceLabel = "Kölner Taxitarif",
        effectiveDateDe = "ab 01.06.2026",
        effectiveDateEn = "from 1 Jun 2026",
        baseDayCents = 490,
        baseNightCents = 490,
        perKmDayCents = 290,
        perKmNightCents = 290,
    ),
    CityTariff(
        cityId = "neuss",
        displayName = "Rhein-Kreis Neuss",
        shortCode = "NE",
        ordinanceLabel = "Taxitarif Rhein-Kreis Neuss",
        effectiveDateDe = "ab 01.12.2024",
        effectiveDateEn = "from 1 Dec 2024",
        baseDayCents = 390,
        baseNightCents = 390,
        perKmDayCents = 270,
        perKmNightCents = 270,
    ),
    CityTariff(
        cityId = "viersen",
        displayName = "Kreis Viersen",
        shortCode = "VIE",
        ordinanceLabel = "Taxitarif Kreis Viersen",
        effectiveDateDe = "ab 01.02.2025",
        effectiveDateEn = "from 1 Feb 2025",
        baseDayCents = 470,
        baseNightCents = 470,
        perKmDayCents = 280,
        perKmNightCents = 310,
    ),
    CityTariff(
        cityId = "krefeld",
        displayName = "Krefeld",
        shortCode = "KR",
        ordinanceLabel = "Krefelder Taxitarif",
        effectiveDateDe = "Basisstufe",
        effectiveDateEn = "base band",
        baseDayCents = 420,
        baseNightCents = 470,
        perKmDayCents = 270,
        perKmNightCents = 270,
        hasTieredNote = true,
    ),
)

private fun normalizeCityKey(raw: String?): String =
    raw.orEmpty()
        .trim()
        .lowercase()
        .replace("ä", "ae")
        .replace("ö", "oe")
        .replace("ü", "ue")
        .replace("ß", "ss")
        .replace(" ", "")
        .replace("-", "")
        .replace("_", "")

/**
 * Resolves the active official city tariff from `/config/app_features.cityId`,
 * safely falling back to Mönchengladbach if unset or unrecognized.
 */
fun cityTariffFor(cityId: String?): CityTariff {
    val key = normalizeCityKey(cityId)
    if (key.isEmpty()) return MOENCHENGLADBACH_TARIFF
    CITY_TARIFFS.firstOrNull { normalizeCityKey(it.cityId) == key }?.let { return it }
    return when {
        key == "mg" || key.startsWith("moenchen") || key.startsWith("monchen") -> CITY_TARIFFS[0]
        key == "d" || key.startsWith("duessel") || key.startsWith("dussel") -> CITY_TARIFFS[1]
        key == "k" || key.startsWith("koeln") || key == "cologne" -> CITY_TARIFFS[2]
        key == "ne" || key.contains("neuss") -> CITY_TARIFFS[3]
        key == "vie" || key.contains("viersen") -> CITY_TARIFFS[4]
        key == "kr" || key.contains("krefeld") -> CITY_TARIFFS[5]
        else -> MOENCHENGLADBACH_TARIFF
    }
}
