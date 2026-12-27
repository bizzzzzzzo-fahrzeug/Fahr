package com.example

import com.example.data.FeatureFlags
import com.example.data.RideKind
import com.example.data.TariffMode
import com.example.data.VAT_RATE_LONG
import com.example.data.VAT_RATE_SHORT
import com.example.data.computeFare
import com.example.data.driverPayoutCents
import com.example.data.fareCents
import com.example.data.formatEuro
import com.example.data.formatVatPercent
import com.example.data.isNightTariffHour
import com.example.data.minutesFor
import com.example.data.vatRateFor
import com.example.data.vatSplit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FareTest {
    @Test
    fun moenchengladbachTaxiDayFareIsBasePlusDistance() {
        // 3.80 EUR base + 5 km * 2.40 EUR/km = 15.80 EUR
        assertEquals(1580, fareCents(RideKind.TAXI, 5.0, 15, nightTariff = false))
    }

    @Test
    fun moenchengladbachTaxiNightFareAppliesHigherPerKmRate() {
        // 3.80 EUR base + 5 km * 2.60 EUR/km = 16.80 EUR
        assertEquals(1680, fareCents(RideKind.TAXI, 5.0, 15, nightTariff = true))
    }

    @Test
    fun nightTariffWindowMatches22To0559() {
        assertTrue(isNightTariffHour(22))
        assertTrue(isNightTariffHour(0))
        assertTrue(isNightTariffHour(5))
        assertFalse(isNightTariffHour(6))
        assertFalse(isNightTariffHour(21))
    }

    @Test
    fun veryShortTaxiRideNeverDropsBelowBaseFare() {
        assertEquals(380, fareCents(RideKind.TAXI, 0.0, 1))
    }

    @Test
    fun mietwagenShortRideUsesMinimumFare() {
        assertEquals(650, fareCents(RideKind.FAHR, 0.5, 3))
    }

    @Test
    fun pricesAreRoundedTo10Cents() {
        assertEquals(0, fareCents(RideKind.TAXI, 3.33, 10) % 10)
        assertEquals(0, fareCents(RideKind.FAHR, 3.33, 10) % 10)
    }

    @Test
    fun xlCostsMoreThanStandardMietwagenRide() {
        assertTrue(fareCents(RideKind.XL, 5.0, 15) > fareCents(RideKind.FAHR, 5.0, 15))
    }

    @Test
    fun vatRateSwitchesFrom7To19Above50Km() {
        assertEquals(VAT_RATE_SHORT, vatRateFor(40.0), 0.0001)
        assertEquals(VAT_RATE_SHORT, vatRateFor(50.0), 0.0001)
        assertEquals(VAT_RATE_LONG, vatRateFor(50.1), 0.0001)
        assertEquals(VAT_RATE_LONG, vatRateFor(105.0), 0.0001)
        assertEquals("7 %", formatVatPercent(VAT_RATE_SHORT))
        assertEquals("19 %", formatVatPercent(VAT_RATE_LONG))
    }

    @Test
    fun vatSplitCalculatesBoth7And19Percent() {
        val shortSplit = vatSplit(1070, VAT_RATE_SHORT)
        assertEquals(1000, shortSplit.net)
        assertEquals(70, shortSplit.vat)

        val longSplit = vatSplit(11900, VAT_RATE_LONG)
        assertEquals(10000, longSplit.net)
        assertEquals(1900, longSplit.vat)
    }

    @Test
    fun airportFlatRatesApplyOnlyWhenFlagEnabled() {
        val onFlags = FeatureFlags.LAUNCH_DEFAULT.copy(airportFlatRatesEnabled = true)
        val dusFlat = computeFare(RideKind.TAXI, km = 40.0, min = 38, destId = "dus", flags = onFlags)
        assertEquals(TariffMode.AIRPORT_FLAT, dusFlat.tariffMode)
        assertEquals(8900, dusFlat.cents)
        assertEquals(VAT_RATE_SHORT, dusFlat.vatRate, 0.0001)

        val nrnFlat = computeFare(RideKind.TAXI, km = 68.0, min = 58, destId = "nrn", flags = onFlags)
        assertEquals(TariffMode.AIRPORT_FLAT, nrnFlat.tariffMode)
        assertEquals(14900, nrnFlat.cents)
        assertEquals(VAT_RATE_LONG, nrnFlat.vatRate, 0.0001)

        val cgnFlat = computeFare(RideKind.TAXI, km = 72.0, min = 62, destId = "cgn", flags = onFlags)
        assertEquals(15900, cgnFlat.cents)

        val einFlat = computeFare(RideKind.TAXI, km = 105.0, min = 85, destId = "ein", flags = onFlags)
        assertEquals(21900, einFlat.cents)

        val offFlags = FeatureFlags.LAUNCH_DEFAULT.copy(airportFlatRatesEnabled = false)
        val metered = computeFare(RideKind.TAXI, km = 40.0, min = 38, destId = "dus", flags = offFlags)
        assertEquals(TariffMode.METERED, metered.tariffMode)
        assertEquals(9980, metered.cents)
    }

    @Test
    fun mindestentgeltFloorAppliesToMietwagenWhenEnabled() {
        val flags = FeatureFlags.LAUNCH_DEFAULT.copy(
            mietwagenEnabled = true,
            mindestentgeltEnabled = true,
            mindestentgeltCents = 1200L,
            airportFlatRatesEnabled = false,
        )
        val result = computeFare(RideKind.FAHR, km = 1.0, min = 4, destId = "altstadt", flags = flags)
        assertEquals(TariffMode.FIXED, result.tariffMode)
        assertEquals(1200, result.cents)
    }

    @Test
    fun featureFlagsLaunchWithTaxiOnlyAndRevealExtraTiersWhenEnabled() {
        assertEquals(listOf(RideKind.TAXI), FeatureFlags.LAUNCH_DEFAULT.enabledKinds())

        val allEnabled = FeatureFlags(
            taxiEnabled = true,
            mietwagenEnabled = true,
            greenEnabled = true,
            xlEnabled = true,
        )
        assertEquals(
            listOf(RideKind.TAXI, RideKind.FAHR, RideKind.GREEN, RideKind.XL),
            allEnabled.enabledKinds(),
        )

        val noneEnabled = FeatureFlags(
            taxiEnabled = false,
            mietwagenEnabled = false,
            greenEnabled = false,
            xlEnabled = false,
        )
        assertEquals(listOf(RideKind.TAXI), noneEnabled.enabledKinds())
    }

    @Test
    fun driverPayoutReflectsTaxiVsMietwagen() {
        assertEquals(2000, driverPayoutCents(2000, RideKind.TAXI))
        assertEquals(1700, driverPayoutCents(2000, RideKind.FAHR))
    }

    @Test
    fun pricesAreWrittenTheGermanWay() {
        assertEquals("14,20\u00A0€", formatEuro(1420))
        assertEquals("9,05\u00A0€", formatEuro(905))
    }

    @Test
    fun drivingTimeGrowsWithDistance() {
        assertTrue(minutesFor(40.0) > minutesFor(12.0))
        assertEquals(29, minutesFor(12.0))
    }
}
