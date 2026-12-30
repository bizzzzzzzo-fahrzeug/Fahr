package com.example.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.util.Calendar
import kotlin.math.max
import kotlin.math.roundToInt

/** Prices are worked out in cents so they never drift. */
@Serializable
enum class RideKind(val wireName: String) {
    @SerialName("taxi")
    TAXI("taxi"),

    @SerialName("fahr")
    FAHR("fahr"),

    @SerialName("green")
    GREEN("green"),

    @SerialName("xl")
    XL("xl");

    companion object {
        fun fromWire(raw: String?): RideKind =
            entries.firstOrNull { it.wireName == raw } ?: TAXI
    }
}

@Serializable
enum class TariffMode(val wireName: String) {
    @SerialName("metered")
    METERED("metered"),

    @SerialName("fixed")
    FIXED("fixed"),

    @SerialName("airport_flat")
    AIRPORT_FLAT("airport_flat");

    companion object {
        fun fromWire(raw: String?): TariffMode =
            entries.firstOrNull { it.wireName == raw } ?: METERED
    }
}

/** German passenger transport carries 7 % VAT up to 50 km, and 19 % above 50 km. */
const val VAT_RATE_SHORT = 0.07
const val VAT_RATE_LONG = 0.19
const val VAT_THRESHOLD_KM = 50.0
const val VAT_RATE = VAT_RATE_SHORT

/** The share of Mietwagen fares that goes to the driver. */
const val DRIVER_SHARE = 0.85

data class Tariff(val base: Int, val perKm: Int, val perMin: Int, val min: Int)

/**
 * Backwards-compatible aliases pointing to the default verified Mönchengladbach Taxiordnung
 * (effective 1 Jul 2024) alongside optional Mietwagen tiers behind feature flags.
 */
val MG_TAXI_BASE_CENTS: Int = MOENCHENGLADBACH_TARIFF.baseDayCents
val MG_TAXI_DAY_PER_KM_CENTS: Int = MOENCHENGLADBACH_TARIFF.perKmDayCents
val MG_TAXI_NIGHT_PER_KM_CENTS: Int = MOENCHENGLADBACH_TARIFF.perKmNightCents

val TARIFFS: Map<RideKind, Tariff> = mapOf(
    RideKind.TAXI to Tariff(
        base = MOENCHENGLADBACH_TARIFF.baseDayCents,
        perKm = MOENCHENGLADBACH_TARIFF.perKmDayCents,
        perMin = 0,
        min = MOENCHENGLADBACH_TARIFF.baseDayCents,
    ),
    RideKind.FAHR to Tariff(base = 350, perKm = 190, perMin = 30, min = 650),
    RideKind.GREEN to Tariff(base = 350, perKm = 190, perMin = 30, min = 650),
    RideKind.XL to Tariff(base = 550, perKm = 270, perMin = 40, min = 950),
)

/** Pre-arranged airport flat rates from Mönchengladbach (gross cents, including VAT). */
val AIRPORT_FLAT_RATES_MG: Map<String, Int> = MOENCHENGLADBACH_TARIFF.airportFlatRates

/** Night tariff window under standard NRW Taxiordnungen: 22:00–05:59. */
fun isNightTariffHour(hourOfDay: Int, cityId: String? = null): Boolean =
    cityTariffFor(cityId).isNightHour(hourOfDay)

fun isNightTariffNow(nowMillis: Long = System.currentTimeMillis(), cityId: String? = null): Boolean {
    val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
    return isNightTariffHour(cal.get(Calendar.HOUR_OF_DAY), cityId)
}

/** German MwSt. rule: 7 % for trips <= 50 km, 19 % for trips > 50 km. */
fun vatRateFor(km: Double): Double =
    if (km <= VAT_THRESHOLD_KM) VAT_RATE_SHORT else VAT_RATE_LONG

/** Driving time estimate using city speed for short hops and highway average for airport trips. */
fun minutesFor(km: Double): Int {
    val avgKmh = if (km >= 25.0) 68.0 else 28.0
    return ((km / avgKmh) * 60.0 + 3.0).roundToInt().coerceAtLeast(3)
}

data class FareResult(
    val cents: Int,
    val tariffMode: TariffMode,
    val vatRate: Double,
    val nightTariff: Boolean,
)

/**
 * Computes a complete ride fare applying Mönchengladbach taxi day/night rules,
 * optional airport flat rates, optional section 51a Mindestbeförderungsentgelt floor
 * for Mietwagen, and dynamic 7 % / 19 % German VAT.
 */
fun computeFare(
    kind: RideKind,
    km: Double,
    min: Int,
    destId: String? = null,
    flags: FeatureFlags = FeatureFlags.LAUNCH_DEFAULT,
    nightTariff: Boolean = false,
): FareResult {
    val cityTariff = cityTariffFor(flags.cityId)
    val vatRate = vatRateFor(km)
    val airportFlat = if (flags.airportFlatRatesEnabled && destId != null) {
        cityTariff.airportFlatRates[destId]
    } else {
        null
    }

    if (airportFlat != null) {
        val adjusted = when (kind) {
            RideKind.XL -> ((airportFlat * 1.35) / 100.0).roundToInt() * 100
            RideKind.FAHR, RideKind.GREEN -> (airportFlat - 400).coerceAtLeast(4500)
            RideKind.TAXI -> airportFlat
        }
        return FareResult(
            cents = adjusted,
            tariffMode = TariffMode.AIRPORT_FLAT,
            vatRate = vatRate,
            nightTariff = nightTariff && kind == RideKind.TAXI && cityTariff.hasSeparateNightRate(),
        )
    }

    val rawCents = if (kind == RideKind.TAXI) {
        val base = cityTariff.baseCents(nightTariff)
        val perKm = cityTariff.perKmCents(nightTariff)
        val raw = base + perKm * km
        val rounded = (raw / 10.0).roundToInt() * 10
        max(base, rounded)
    } else {
        val t = TARIFFS.getValue(kind)
        val raw = t.base + t.perKm * km + t.perMin * min
        val rounded = (raw / 10.0).roundToInt() * 10
        val floored = max(t.min, rounded)
        if (flags.mindestentgeltEnabled && flags.mindestentgeltCents > 0L) {
            max(floored, flags.mindestentgeltCents.toInt())
        } else {
            floored
        }
    }

    return FareResult(
        cents = rawCents,
        tariffMode = if (kind == RideKind.TAXI) TariffMode.METERED else TariffMode.FIXED,
        vatRate = vatRate,
        nightTariff = nightTariff && kind == RideKind.TAXI && cityTariff.hasSeparateNightRate(),
    )
}

/** Backwards-compatible helper returning gross fare in cents, rounded to 10 cents. */
fun fareCents(kind: RideKind, km: Double, min: Int, nightTariff: Boolean = false): Int {
    return computeFare(
        kind = kind,
        km = km,
        min = min,
        destId = null,
        flags = FeatureFlags.LAUNCH_DEFAULT.copy(airportFlatRatesEnabled = false),
        nightTariff = nightTariff,
    ).cents
}

data class VatSplit(val net: Int, val vat: Int, val rate: Double = VAT_RATE_SHORT)

/** Splits a gross price that includes VAT into its net amount and the VAT inside it. */
fun vatSplit(totalCents: Int, vatRate: Double = VAT_RATE_SHORT): VatSplit {
    val safeRate = if (vatRate >= 0.15) VAT_RATE_LONG else VAT_RATE_SHORT
    val net = (totalCents / (1.0 + safeRate)).roundToInt()
    return VatSplit(net = net, vat = totalCents - net, rate = safeRate)
}

/** Taxi meters keep the metered fare; Mietwagen tiers pay out the 85 % partner share. */
fun driverPayoutCents(totalCents: Int, kind: RideKind = RideKind.FAHR): Int {
    return if (kind == RideKind.TAXI) totalCents else (totalCents * DRIVER_SHARE).roundToInt()
}

/** 1420 -> "14,20 €", as prices are written in Germany. */
fun formatEuro(cents: Int): String {
    val safe = max(0, cents)
    val whole = safe / 100
    val rest = (safe % 100).toString().padStart(2, '0')
    return "$whole,$rest\u00A0€"
}

fun formatVatPercent(vatRate: Double): String =
    if (vatRate >= 0.15) "19 %" else "7 %"
