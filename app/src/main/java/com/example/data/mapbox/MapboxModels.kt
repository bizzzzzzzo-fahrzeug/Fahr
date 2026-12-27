package com.example.data.mapbox

import kotlinx.serialization.Serializable

@Serializable
data class GeoPoint(
    val lat: Double,
    val lng: Double,
)

@Serializable
data class MapboxRoute(
    val destId: String,
    val pickupLat: Double,
    val pickupLng: Double,
    val points: List<GeoPoint>,
    val km: Double,
    val minutes: Int,
    val fromMapbox: Boolean = true,
)

@Serializable
data class StoredPlace(
    val id: String,
    val name: String,
    val area: String,
    val lat: Double,
    val lng: Double,
    val iconName: String = "PIN",
)
