package com.example.data

import androidx.annotation.Keep
import com.google.firebase.firestore.IgnoreExtraProperties

/**
 * Server-driven PBefG fleet and tariff feature flags loaded from `/config/app_features`.
 * Safe launch defaults enable Licensed Taxi only while keeping Mietwagen, Green, XL,
 * and optional section 51a Mindestbeförderungsentgelt off until flipped in Firebase Console.
 */
@Keep
@IgnoreExtraProperties
data class FeatureFlags(
    val taxiEnabled: Boolean = true,
    val mietwagenEnabled: Boolean = false,
    val greenEnabled: Boolean = false,
    val xlEnabled: Boolean = false,
    val rueckkehrpflichtEnabled: Boolean = true,
    val mindestentgeltEnabled: Boolean = false,
    val mindestentgeltCents: Long = 0L,
    val airportFlatRatesEnabled: Boolean = true,
    val cityId: String = DEFAULT_CITY_ID,
) {
    /** Returns ride tiers enabled for riders and drivers; always falls back safely to Taxi. */
    fun enabledKinds(): List<RideKind> {
        val list = buildList {
            if (taxiEnabled) add(RideKind.TAXI)
            if (mietwagenEnabled) add(RideKind.FAHR)
            if (greenEnabled) add(RideKind.GREEN)
            if (xlEnabled) add(RideKind.XL)
        }
        return list.ifEmpty { listOf(RideKind.TAXI) }
    }

    fun isKindEnabled(kind: RideKind): Boolean = kind in enabledKinds()

    fun defaultKind(): RideKind = enabledKinds().first()

    /** True if any Mietwagen-regulated tier is currently turned on. */
    fun hasAnyMietwagenTier(): Boolean = mietwagenEnabled || greenEnabled || xlEnabled

    companion object {
        const val DEFAULT_CITY_ID = "moenchengladbach"
        val LAUNCH_DEFAULT = FeatureFlags()
    }
}
