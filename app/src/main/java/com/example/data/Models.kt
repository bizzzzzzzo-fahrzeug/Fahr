package com.example.data

import com.example.data.cloud.AppRole
import com.example.data.cloud.RideMessage
import com.example.data.cloud.UserProfile
import com.example.data.mapbox.MapboxRoute
import com.example.data.mapbox.StoredPlace
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class Driver(
    val name: String,
    val rating: String,
    val car: String,
    val plate: String,
)

@Serializable
data class Trip(
    val id: String,
    val destId: String,
    val kind: RideKind,
    val km: Double,
    val min: Int,
    val cents: Int,
    val endedAt: Long,
    val driver: Driver,
    val rating: Int = 0,
    val pickupName: String? = null,
    val destName: String? = null,
    val destArea: String? = null,
    val destLat: Double? = null,
    val destLng: Double? = null,
    val tariffMode: TariffMode = TariffMode.METERED,
    val nightTariff: Boolean = false,
    val vatRate: Double = VAT_RATE_SHORT,
)

@Serializable
enum class RidePhase {
    @SerialName("searching")
    SEARCHING,

    @SerialName("arriving")
    ARRIVING,

    @SerialName("onboard")
    ONBOARD,
}

@Serializable
data class ActiveRide(
    val id: String = "",
    val phase: RidePhase,
    val destId: String,
    val destName: String = "",
    val destArea: String = "",
    val destLat: Double = 0.0,
    val destLng: Double = 0.0,
    val kind: RideKind,
    val tariffMode: TariffMode = TariffMode.METERED,
    val nightTariff: Boolean = false,
    val vatRate: Double = VAT_RATE_SHORT,
    val km: Double,
    val min: Int,
    val cents: Int,
    val driver: Driver?,
    val driverLat: Double? = null,
    val driverLng: Double? = null,
    val pickupMin: Int = 3,
    val pickupLat: Double? = null,
    val pickupLng: Double? = null,
    val pickupName: String? = null,
)

@Serializable
data class DriverJob(
    val id: String,
    val from: String,
    val to: String,
    val destId: String = "",
    val destArea: String = "",
    val km: Double,
    val min: Int,
    val cents: Int,
    val kind: RideKind = RideKind.TAXI,
    val tariffMode: TariffMode = TariffMode.METERED,
    val nightTariff: Boolean = false,
    val vatRate: Double = VAT_RATE_SHORT,
    val at: Long,
    val riderName: String = "",
    val pickupLat: Double = PICKUP.lat,
    val pickupLng: Double = PICKUP.lng,
    val destLat: Double = PICKUP.lat,
    val destLng: Double = PICKUP.lng,
)

/** Live UI state combining local role/map preferences and cloud Firestore data. */
data class AppState(
    val lang: Lang = Lang.DE,
    val selectedRole: AppRole = AppRole.RIDER,
    val destId: String? = null,
    val kind: RideKind = RideKind.TAXI,
    val flags: FeatureFlags = FeatureFlags.LAUNCH_DEFAULT,
    val profile: UserProfile? = null,
    val userEmail: String = "",
    val userDisplayName: String = "",
    val ride: ActiveRide? = null,
    val trips: List<Trip> = emptyList(),
    val online: Boolean = false,
    val activeDriverRide: DriverJob? = null,
    val activeDriverRidePhase: RidePhase = RidePhase.ARRIVING,
    val openRequests: List<DriverJob> = emptyList(),
    val outOfRangeRequestCount: Int = 0,
    val showAllRegions: Boolean = false,
    val selectedRequestId: String? = null,
    val request: DriverJob? = null,
    val jobs: List<DriverJob> = emptyList(),
    val chatRideId: String? = null,
    val chatMessages: List<RideMessage> = emptyList(),
    val savedPlaces: List<StoredPlace> = emptyList(),
    val pickupOverride: StoredPlace? = null,
    val activeRoute: MapboxRoute? = null,
    val approachRoute: MapboxRoute? = null,
    val cloudError: String? = null,
    val isLoadingCloud: Boolean = true,
)

fun AppState.currentPickup(): Place = pickupOverride?.toPlace() ?: PICKUP

data class RideQuote(
    val km: Double,
    val min: Int,
    val cents: Int,
    val tariffMode: TariffMode = TariffMode.METERED,
    val vatRate: Double = VAT_RATE_SHORT,
    val nightTariff: Boolean = false,
)

const val PICKUP_WAIT_MIN = 3
const val DISPATCH_RADIUS_KM = 8.0

fun quoteFor(
    destId: String,
    kind: RideKind,
    pickup: Place = PICKUP,
    savedPlaces: List<StoredPlace> = emptyList(),
    routeOverride: MapboxRoute? = null,
    flags: FeatureFlags = FeatureFlags.LAUNCH_DEFAULT,
    nightTariff: Boolean = isNightTariffNow(cityId = flags.cityId),
): RideQuote {
    val dest = placeById(destId, savedPlaces) ?: PLACES.first()
    val matchingRoute = routeOverride?.takeIf {
        it.destId == destId &&
            kotlin.math.abs(it.pickupLat - pickup.lat) < 0.0005 &&
            kotlin.math.abs(it.pickupLng - pickup.lng) < 0.0005
    }
    val km = matchingRoute?.km ?: roadKm(pickup, dest)
    val min = matchingRoute?.minutes ?: minutesFor(km)
    val fare = computeFare(
        kind = kind,
        km = km,
        min = min,
        destId = destId,
        flags = flags,
        nightTariff = nightTariff,
    )
    return RideQuote(
        km = km,
        min = min,
        cents = fare.cents,
        tariffMode = fare.tariffMode,
        vatRate = fare.vatRate,
        nightTariff = fare.nightTariff,
    )
}
