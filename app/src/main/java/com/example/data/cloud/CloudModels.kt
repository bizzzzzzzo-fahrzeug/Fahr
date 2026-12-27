package com.example.data.cloud

import androidx.annotation.Keep
import com.example.data.Driver
import com.example.data.PICKUP
import com.example.data.RideKind
import com.example.data.TariffMode
import com.example.data.Trip
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class AppRole(val wireName: String) {
    @SerialName("rider")
    RIDER("rider"),

    @SerialName("driver")
    DRIVER("driver"),
}

enum class DriverApprovalStatus(val wireName: String) {
    NONE("none"),
    PENDING("pending"),
    APPROVED("approved"),
    REJECTED("rejected");

    companion object {
        fun fromWire(raw: String?): DriverApprovalStatus =
            entries.firstOrNull { it.wireName == raw } ?: NONE
    }
}

enum class RideStatus(val wireName: String) {
    REQUESTED("requested"),
    ACCEPTED("accepted"),
    ONBOARD("onboard"),
    COMPLETED("completed"),
    CANCELLED("cancelled");

    companion object {
        fun fromWire(raw: String?): RideStatus =
            entries.firstOrNull { it.wireName == raw } ?: REQUESTED
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val fullName: String = "",
    val email: String = "",
    val phone: String = "",
    val car: String = "",
    val plate: String = "",
    val vehicleKind: String = RideKind.TAXI.wireName,
    val homeBase: String = "",
    val homeBaseLat: Double? = null,
    val homeBaseLng: Double? = null,
    val driverApproved: Boolean = false,
    val driverApprovalStatus: String = DriverApprovalStatus.NONE.wireName,
    val approvalNote: String = "",
    @ServerTimestamp val approvalReviewedAt: Timestamp? = null,
    val pScheinNumber: String = "",
    val pScheinExpiry: String = "",
    val concessionNumber: String = "",
    val ordnungsnummer: String = "",
    val online: Boolean = false,
    val returningToBase: Boolean = false,
    val driverLat: Double? = null,
    val driverLng: Double? = null,
    @ServerTimestamp val driverSeenAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun fleetKind(): RideKind = RideKind.fromWire(vehicleKind)

    fun approvalStatusEnum(): DriverApprovalStatus =
        if (driverApproved) DriverApprovalStatus.APPROVED else DriverApprovalStatus.fromWire(driverApprovalStatus)

    fun hasVehicleDetails(): Boolean =
        fullName.isNotBlank() && car.isNotBlank() && plate.isNotBlank()

    fun hasHomeBase(): Boolean = homeBase.isNotBlank()
}

@Keep
@IgnoreExtraProperties
data class RideMessage(
    @DocumentId val id: String = "",
    val senderId: String = "",
    val senderRole: String = AppRole.RIDER.wireName,
    val senderName: String = "",
    val text: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class RideRecord(
    @DocumentId val id: String = "",
    val riderId: String = "",
    val riderName: String = "",
    val driverId: String? = null,
    val driverName: String? = null,
    val driverCar: String? = null,
    val driverPlate: String? = null,
    val driverRating: String? = null,
    val driverLat: Double? = null,
    val driverLng: Double? = null,
    val status: String = RideStatus.REQUESTED.wireName,
    val kind: String = RideKind.TAXI.wireName,
    val tariffMode: String = TariffMode.METERED.wireName,
    val nightTariff: Boolean = false,
    val pickupName: String = PICKUP.name,
    val pickupLat: Double = PICKUP.lat,
    val pickupLng: Double = PICKUP.lng,
    val destId: String = "",
    val destName: String = "",
    val destArea: String = "",
    val destLat: Double = 0.0,
    val destLng: Double = 0.0,
    val km: Double = 0.0,
    val minutes: Long = 0L,
    val cents: Long = 0L,
    val vatRate: Double = 0.07,
    val declinedBy: List<String> = emptyList(),
    val rating: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val acceptedAt: Timestamp? = null,
    @ServerTimestamp val pickedUpAt: Timestamp? = null,
    @ServerTimestamp val completedAt: Timestamp? = null,
    @ServerTimestamp val cancelledAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun statusEnum(): RideStatus = RideStatus.fromWire(status)
    fun kindEnum(): RideKind = RideKind.fromWire(kind)
    fun tariffModeEnum(): TariffMode = TariffMode.fromWire(tariffMode)

    fun toTrip(): Trip {
        val endedMillis = (completedAt ?: updatedAt ?: createdAt)?.toDate()?.time
            ?: System.currentTimeMillis()
        return Trip(
            id = id,
            destId = destId,
            destName = destName.ifBlank { null },
            destArea = destArea.ifBlank { null },
            destLat = destLat,
            destLng = destLng,
            kind = kindEnum(),
            tariffMode = tariffModeEnum(),
            nightTariff = nightTariff,
            vatRate = vatRate,
            km = km,
            min = minutes.toInt(),
            cents = cents.toInt(),
            endedAt = endedMillis,
            driver = Driver(
                name = driverName.orEmpty().ifBlank { "Fahrer" },
                rating = driverRating.orEmpty().ifBlank { "4,90" },
                car = driverCar.orEmpty().ifBlank { "Taxi" },
                plate = driverPlate.orEmpty().ifBlank { "MG TX" },
            ),
            rating = rating.toInt().coerceIn(0, 5),
            pickupName = pickupName,
        )
    }
}
