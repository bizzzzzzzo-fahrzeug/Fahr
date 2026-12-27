package com.example.data

data class RideOption(
    val kind: RideKind,
    val name: String,
    val estimate: Boolean = false,
)

// Ordered with Licensed Taxi first for the Mönchengladbach taxi-first launch.
val RIDE_OPTIONS: List<RideOption> = listOf(
    RideOption(kind = RideKind.TAXI, name = "Taxi", estimate = true),
    RideOption(kind = RideKind.FAHR, name = "Fahr"),
    RideOption(kind = RideKind.GREEN, name = "Fahr Green"),
    RideOption(kind = RideKind.XL, name = "Fahr XL"),
)

fun rideOptionsFor(flags: FeatureFlags): List<RideOption> {
    val enabled = flags.enabledKinds()
    return RIDE_OPTIONS.filter { it.kind in enabled }
}

fun rideName(kind: RideKind): String =
    RIDE_OPTIONS.find { it.kind == kind }?.name ?: "Taxi"
