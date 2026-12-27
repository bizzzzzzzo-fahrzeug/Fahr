package com.example.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.Flight
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Tram
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.data.PlaceIcon
import com.example.data.RideKind

fun PlaceIcon.toImageVector(): ImageVector = when (this) {
    PlaceIcon.TRAM -> Icons.Outlined.Tram
    PlaceIcon.FLIGHT -> Icons.Outlined.Flight
    PlaceIcon.PIN -> Icons.Outlined.LocationOn
}

fun RideKind.toImageVector(): ImageVector = when (this) {
    RideKind.FAHR -> Icons.Filled.DirectionsCar
    RideKind.GREEN -> Icons.Filled.Eco
    RideKind.XL -> Icons.Filled.Groups
    RideKind.TAXI -> Icons.Outlined.DirectionsCar
}
