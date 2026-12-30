package com.example.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.data.ActiveRide
import com.example.data.AppState
import com.example.data.FahrStrings
import com.example.data.FeatureFlags
import com.example.data.HUBS
import com.example.data.Lang
import com.example.data.PICKUP_WAIT_MIN
import com.example.data.Place
import com.example.data.RideKind
import com.example.data.RidePhase
import com.example.data.TariffMode
import com.example.data.cityTariffFor
import com.example.data.currentPickup
import com.example.data.dayLabel
import com.example.data.formatClock
import com.example.data.formatEuro
import com.example.data.formatKm
import com.example.data.mapbox.GeoPoint
import com.example.data.mapbox.MapboxClient
import com.example.data.mapbox.MapboxRoute
import com.example.data.mapbox.StoredPlace
import com.example.data.placeById
import com.example.data.quoteFor
import com.example.data.rideName
import com.example.data.rideOptionsFor
import com.example.data.roleStringsFor
import com.example.data.straightKm
import com.example.data.stringsFor
import com.example.ui.components.FahrMap
import com.example.ui.components.FahrRow
import com.example.ui.components.LicensePlate
import com.example.ui.components.toImageVector
import com.example.ui.theme.FahrRadius
import com.example.ui.theme.FahrSpace
import com.example.ui.theme.LocalFahrExtras
import kotlin.math.roundToInt

@SuppressLint("MissingPermission")
private fun readLastKnownLatLng(context: Context): Pair<Double, Double>? {
    val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
    val providers = listOf(
        LocationManager.GPS_PROVIDER,
        LocationManager.NETWORK_PROVIDER,
        LocationManager.PASSIVE_PROVIDER,
    )
    for (provider in providers) {
        val loc = runCatching { lm.getLastKnownLocation(provider) }.getOrNull()
        if (loc != null) return loc.latitude to loc.longitude
    }
    return null
}

@Composable
fun RideScreen(
    state: AppState,
    mapboxClient: MapboxClient,
    isRouteLoading: Boolean,
    onToggleLang: () -> Unit,
    onOpenAccount: () -> Unit,
    onRetrySync: () -> Unit,
    onOpenDestination: () -> Unit,
    onSelectDest: (String?) -> Unit,
    onSelectKind: (RideKind) -> Unit,
    onRequestRide: () -> Unit,
    onCancelRide: () -> Unit,
    onMessageDriver: (rideId: String, driverName: String) -> Unit = { _, _ -> },
    onLocationResolved: (Double, Double) -> Unit,
    onLocationDenied: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val t = stringsFor(state.lang)
    val r = roleStringsFor(state.lang)
    val pickup = state.currentPickup()
    val ride = state.ride
    val dest = if (ride != null) {
        placeById(ride.destId, state.savedPlaces) ?: Place(
            id = ride.destId,
            name = ride.destName.ifBlank { t.tripsRideFallback },
            area = ride.destArea,
            lat = ride.destLat,
            lng = ride.destLng,
            icon = com.example.data.PlaceIcon.PIN,
        )
    } else {
        placeById(state.destId, state.savedPlaces)
    }
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val now = System.currentTimeMillis()
    val scrollState = rememberScrollState()

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            readLastKnownLatLng(context)?.let { (lat, lng) ->
                onLocationResolved(lat, lng)
            }
        } else {
            onLocationDenied()
        }
    }

    fun requestCurrentLocation() {
        val hasFine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (hasFine || hasCoarse) {
            readLastKnownLatLng(context)?.let { (lat, lng) ->
                onLocationResolved(lat, lng)
            }
        } else {
            permissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                ),
            )
        }
    }

    val mapPickup = if (ride != null && ride.pickupLat != null && ride.pickupLng != null) {
        Place(
            id = "ride_pickup_${ride.id}",
            name = ride.pickupName?.ifBlank { pickup.name } ?: pickup.name,
            area = pickup.area,
            lat = ride.pickupLat,
            lng = ride.pickupLng,
            icon = com.example.data.PlaceIcon.PIN,
        )
    } else {
        pickup
    }

    val driverGeo = if (ride?.driverLat != null && ride.driverLng != null) {
        GeoPoint(ride.driverLat, ride.driverLng)
    } else {
        null
    }
    val matchingApproachRoute = if (ride != null && ride.phase == RidePhase.ARRIVING) {
        state.approachRoute?.takeIf { it.destId == "approach_${ride.id}" }
    } else {
        null
    }
    val arrivalMetrics: Pair<Int, Double>? = if (ride?.phase == RidePhase.ARRIVING && driverGeo != null) {
        val straightDist = straightKm(driverGeo.lat, driverGeo.lng, mapPickup.lat, mapPickup.lng)
        val km = matchingApproachRoute?.km ?: (straightDist * 1.25)
        val min = matchingApproachRoute?.minutes ?: (km / 0.45).roundToInt().coerceAtLeast(1)
        min to km
    } else {
        null
    }
    val trackingBadgeText: String? = when {
        ride?.phase == RidePhase.ARRIVING && arrivalMetrics != null -> {
            val (etaMin, etaKm) = arrivalMetrics
            if (etaKm <= 0.12) t.trackingArrivingNow else t.trackingLiveEta(etaMin, formatKm(etaKm))
        }
        ride?.phase == RidePhase.ARRIVING -> t.trackingWaitingGps
        else -> null
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(scrollState)
            .padding(bottom = FahrSpace.group),
    ) {
        FahrMap(
            tall = (dest == null && ride == null) || ride?.phase == RidePhase.ARRIVING,
            pickup = mapPickup,
            destination = dest,
            route = state.activeRoute?.takeIf { dest != null && it.destId == dest.id },
            isRouteLoading = isRouteLoading,
            driverProgress = null,
            driverGeoPoint = driverGeo,
            approachRoute = matchingApproachRoute,
            ridePhase = ride?.phase,
            trackingBadgeText = trackingBadgeText,
            mapboxClient = mapboxClient,
            t = t,
            onToggleLang = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onToggleLang()
            },
            onOpenAccount = onOpenAccount,
            onRequestLocation = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                requestCurrentLocation()
            },
        )

        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp),
            ) {
                if (state.cloudError != null) {
                    Card(
                        shape = RoundedCornerShape(FahrRadius.control),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = FahrSpace.margin, vertical = FahrSpace.stack),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = FahrSpace.item, vertical = FahrSpace.stack),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = state.cloudError,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = onRetrySync) {
                                Text(t.retry)
                            }
                        }
                    }
                }

                when {
                    ride != null -> ActiveRideSection(
                        ride = ride,
                        pickup = mapPickup,
                        destName = dest?.name ?: ride.destName,
                        arrivalMetrics = arrivalMetrics,
                        t = t,
                        messageDriverLabel = r.messageDriver,
                        nowMillis = now,
                        onMessageDriver = {
                            val dName = ride.driver?.name?.ifBlank { "Fahrer" } ?: "Fahrer"
                            onMessageDriver(ride.id, dName)
                        },
                        onCancel = onCancelRide,
                    )

                    dest != null -> DestinationSelectedSection(
                        destId = dest.id,
                        destName = dest.name,
                        pickup = pickup,
                        savedPlaces = state.savedPlaces,
                        activeRoute = state.activeRoute,
                        flags = state.flags,
                        lang = state.lang,
                        selectedKind = state.kind,
                        t = t,
                        nowMillis = now,
                        onChangeDest = onOpenDestination,
                        onClearDest = { onSelectDest(null) },
                        onSelectKind = { kind ->
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectKind(kind)
                        },
                        onRequest = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onRequestRide()
                        },
                    )

                    else -> IdleRideSection(
                        state = state,
                        pickup = pickup,
                        t = t,
                        nowMillis = now,
                        onOpenDestination = onOpenDestination,
                        onChoosePlace = { id ->
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectDest(id)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun IdleRideSection(
    state: AppState,
    pickup: Place,
    t: FahrStrings,
    nowMillis: Long,
    onOpenDestination: () -> Unit,
    onChoosePlace: (String) -> Unit,
) {
    val extras = LocalFahrExtras.current
    val recent = state.trips.take(3)
    val defaultKind = state.flags.defaultKind()

    Card(
        shape = RoundedCornerShape(FahrRadius.card),
        colors = CardDefaults.cardColors(containerColor = extras.cardContainer),
        border = extras.depthBorder,
        elevation = CardDefaults.cardElevation(defaultElevation = extras.cardElevation),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = FahrSpace.margin)
            .offset(y = (-20).dp),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .padding(horizontal = FahrSpace.inset),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(FahrSpace.item),
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.onBackground),
                )
                Text(
                    text = pickup.name,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = t.pickup,
                    style = MaterialTheme.typography.bodyMedium,
                    color = extras.mutedForeground,
                )
            }
            HorizontalDivider(
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant,
                modifier = Modifier.padding(start = 38.dp),
            )
            Row(
                modifier = Modifier
                    .testTag("where_to_button")
                    .fillMaxWidth()
                    .heightIn(min = 68.dp)
                    .clickable(role = Role.Button, onClick = onOpenDestination)
                    .semantics(mergeDescendants = true) { contentDescription = t.whereToA11y }
                    .padding(horizontal = FahrSpace.inset, vertical = FahrSpace.stack),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(FahrSpace.item),
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(extras.signFill)
                        .border(1.5.dp, MaterialTheme.colorScheme.onBackground, RoundedCornerShape(2.dp)),
                )
                Text(
                    text = t.whereTo,
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = Icons.Outlined.Search,
                    contentDescription = null,
                    tint = extras.mutedForeground,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }

    Text(
        text = t.hubs,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.padding(start = FahrSpace.margin, end = FahrSpace.margin, top = FahrSpace.item),
    )

    LazyRow(
        contentPadding = PaddingValues(horizontal = FahrSpace.margin),
        horizontalArrangement = Arrangement.spacedBy(FahrSpace.item),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = FahrSpace.item),
    ) {
        items(HUBS, key = { it.id }) { place ->
            val q = quoteFor(
                destId = place.id,
                kind = defaultKind,
                pickup = pickup,
                savedPlaces = state.savedPlaces,
                flags = state.flags,
            )
            Card(
                onClick = { onChoosePlace(place.id) },
                shape = RoundedCornerShape(FahrRadius.card),
                colors = CardDefaults.cardColors(containerColor = extras.cardContainer),
                modifier = Modifier
                    .testTag("hub_card_${place.id}")
                    .width(164.dp)
                    .heightIn(min = 138.dp)
                    .semantics(mergeDescendants = true) {
                        contentDescription = t.hubA11y(place.name, formatEuro(q.cents), q.min)
                    },
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .heightIn(min = 138.dp)
                        .padding(FahrSpace.inset),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Icon(
                        imageVector = place.icon.toImageVector(),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.size(24.dp),
                    )
                    Column {
                        Text(
                            text = place.name,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 2,
                        )
                        Text(
                            text = formatEuro(q.cents),
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                }
            }
        }
    }

    if (recent.isNotEmpty()) {
        Text(
            text = t.rideAgain,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(
                start = FahrSpace.margin,
                end = FahrSpace.margin,
                top = FahrSpace.group,
                bottom = FahrSpace.inline,
            ),
        )
        recent.forEachIndexed { index, trip ->
            val place = placeById(trip.destId, state.savedPlaces)
            val title = place?.name ?: trip.destName ?: return@forEachIndexed
            val q = if (place != null) {
                quoteFor(place.id, defaultKind, pickup = pickup, savedPlaces = state.savedPlaces, flags = state.flags).cents
            } else {
                trip.cents
            }
            FahrRow(
                icon = (place?.icon ?: com.example.data.PlaceIcon.PIN).toImageVector(),
                title = title,
                detail = "${dayLabel(trip.endedAt, state.lang, nowMillis)}, ${rideName(trip.kind)}",
                value = formatEuro(q),
                onClick = { if (place != null) onChoosePlace(place.id) },
                accessibilityLabel = t.rideAgainTo(title),
                testTag = "recent_trip_${trip.id}",
                last = index == recent.lastIndex,
            )
        }
    }
}

@Composable
private fun DestinationSelectedSection(
    destId: String,
    destName: String,
    pickup: Place,
    savedPlaces: List<StoredPlace>,
    activeRoute: MapboxRoute?,
    flags: FeatureFlags,
    lang: Lang,
    selectedKind: RideKind,
    t: FahrStrings,
    nowMillis: Long,
    onChangeDest: () -> Unit,
    onClearDest: () -> Unit,
    onSelectKind: (RideKind) -> Unit,
    onRequest: () -> Unit,
) {
    val extras = LocalFahrExtras.current
    val cityTariff = cityTariffFor(flags.cityId)
    val options = rideOptionsFor(flags)
    val effectiveKind = if (options.any { it.kind == selectedKind }) selectedKind else options.first().kind
    val selectedOption = options.find { it.kind == effectiveKind } ?: options.first()
    val selectedQuote = quoteFor(
        destId = destId,
        kind = effectiveKind,
        pickup = pickup,
        savedPlaces = savedPlaces,
        routeOverride = activeRoute,
        flags = flags,
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = FahrSpace.margin, vertical = FahrSpace.inline),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FahrSpace.item),
    ) {
        Column(
            modifier = Modifier
                .testTag("change_destination_button")
                .weight(1f)
                .heightIn(min = 56.dp)
                .clickable(role = Role.Button, onClick = onChangeDest)
                .semantics(mergeDescendants = true) { contentDescription = t.goingTo(destName) },
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = destName,
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = t.fromPickup(formatKm(selectedQuote.km), pickup.name),
                style = MaterialTheme.typography.bodyMedium,
                color = extras.mutedForeground,
            )
        }
        IconButton(
            onClick = onClearDest,
            modifier = Modifier
                .testTag("clear_destination_button")
                .semantics { contentDescription = t.clearDest },
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(extras.secondaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }

    // Tariff + VAT badge row
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = FahrSpace.margin, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(FahrSpace.stack),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val badgeText = when (selectedQuote.tariffMode) {
            TariffMode.AIRPORT_FLAT -> "${t.airportFlatPrice} · ${cityTariff.shortCode}"
            TariffMode.FIXED -> t.fixedPrice
            TariffMode.METERED -> if (selectedQuote.nightTariff) {
                "${t.nightTariffBadge} · ${cityTariff.shortCode}"
            } else {
                "${t.estimatedPrice} · ${cityTariff.shortCode}"
            }
        }
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = extras.secondaryContainer,
        ) {
            Text(
                text = badgeText,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
        Text(
            text = t.vatHint(selectedQuote.vatRate),
            style = MaterialTheme.typography.bodySmall,
            color = extras.mutedForeground,
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = FahrSpace.item, start = FahrSpace.item, end = FahrSpace.item),
        verticalArrangement = Arrangement.spacedBy(FahrSpace.inline),
    ) {
        options.forEach { option ->
            val q = quoteFor(
                destId = destId,
                kind = option.kind,
                pickup = pickup,
                savedPlaces = savedPlaces,
                routeOverride = activeRoute,
                flags = flags,
            )
            val isSelected = option.kind == effectiveKind
            val bg = if (isSelected) extras.signFill else Color.Transparent
            val fg = if (isSelected) extras.signInk else MaterialTheme.colorScheme.onBackground
            val subFg = if (isSelected) extras.signInk else extras.mutedForeground
            val prefix = if (q.tariffMode == TariffMode.METERED) "ca. " else ""
            val priceText = "$prefix${formatEuro(q.cents)}"
            val optionDetail = if (option.kind == RideKind.TAXI) {
                cityTariff.taxiSubtitle(lang)
            } else {
                t.rideDetail.getValue(option.kind)
            }

            Row(
                modifier = Modifier
                    .testTag("ride_option_${option.kind.name.lowercase()}")
                    .fillMaxWidth()
                    .heightIn(min = 64.dp)
                    .clip(RoundedCornerShape(FahrRadius.control))
                    .background(bg)
                    .clickable(role = Role.RadioButton) { onSelectKind(option.kind) }
                    .semantics(mergeDescendants = true) {
                        role = Role.RadioButton
                        selected = isSelected
                        contentDescription = "${option.name}, $optionDetail, ${formatEuro(q.cents)}"
                    }
                    .padding(horizontal = FahrSpace.stack, vertical = FahrSpace.stack),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(FahrSpace.item),
            ) {
                Icon(
                    imageVector = option.kind.toImageVector(),
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(24.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = option.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = fg,
                    )
                    Text(
                        text = if (isSelected) {
                            val arrivalMillis = nowMillis + (PICKUP_WAIT_MIN + q.min) * 60_000L
                            t.arrive(formatClock(arrivalMillis))
                        } else {
                            optionDetail
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = subFg,
                    )
                }
                Text(
                    text = priceText,
                    style = MaterialTheme.typography.titleLarge,
                    color = fg,
                )
            }
        }
    }

    Button(
        onClick = onRequest,
        shape = RoundedCornerShape(FahrRadius.control),
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
        ),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = extras.cardElevation),
        modifier = Modifier
            .testTag("request_ride_button")
            .fillMaxWidth()
            .padding(horizontal = FahrSpace.margin, vertical = FahrSpace.inset)
            .heightIn(min = 56.dp),
    ) {
        Text(
            text = t.requestRide(selectedOption.name),
            style = MaterialTheme.typography.titleLarge,
        )
    }
}

@Composable
private fun ActiveRideSection(
    ride: ActiveRide,
    pickup: Place,
    destName: String,
    arrivalMetrics: Pair<Int, Double>?,
    t: FahrStrings,
    messageDriverLabel: String,
    nowMillis: Long,
    onMessageDriver: () -> Unit,
    onCancel: () -> Unit,
) {
    val extras = LocalFahrExtras.current
    val driver = ride.driver
    val firstName = driver?.name?.substringBefore(" ").orEmpty()
    val searching = ride.phase == RidePhase.SEARCHING || driver == null
    val meetName = ride.pickupName ?: pickup.name
    val headline = when {
        searching -> t.findingDriver
        ride.phase == RidePhase.ARRIVING && arrivalMetrics != null && arrivalMetrics.second <= 0.12 -> t.trackingArrivingNow
        ride.phase == RidePhase.ARRIVING -> t.pullingUp(firstName)
        else -> t.onTheWay(destName)
    }
    val detail = when {
        searching -> t.rideTo(rideName(ride.kind), destName)
        ride.phase == RidePhase.ARRIVING && arrivalMetrics != null && arrivalMetrics.second > 0.12 ->
            t.trackingEtaDetail(arrivalMetrics.first, formatKm(arrivalMetrics.second), meetName)
        ride.phase == RidePhase.ARRIVING -> t.meetAt(meetName)
        else -> t.arriveAround(formatClock(nowMillis + ride.min * 60_000L))
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = FahrSpace.margin, vertical = FahrSpace.inline),
    ) {
        Text(
            text = headline,
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
            text = detail,
            style = MaterialTheme.typography.bodyLarge,
            color = extras.mutedForeground,
        )

        Spacer(modifier = Modifier.height(FahrSpace.group))

        if (searching) {
            Column(
                modifier = Modifier.semantics(mergeDescendants = true) {
                    contentDescription = t.lookingForCar
                },
            ) {
                Box(
                    modifier = Modifier
                        .width(220.dp)
                        .height(56.dp)
                        .clip(RoundedCornerShape(FahrRadius.control))
                        .background(extras.secondaryContainer),
                )
                Spacer(modifier = Modifier.height(FahrSpace.item))
                Box(
                    modifier = Modifier
                        .width(180.dp)
                        .height(20.dp)
                        .clip(RoundedCornerShape(FahrRadius.control))
                        .background(extras.secondaryContainer),
                )
                Spacer(modifier = Modifier.height(FahrSpace.stack))
                Box(
                    modifier = Modifier
                        .width(120.dp)
                        .height(20.dp)
                        .clip(RoundedCornerShape(FahrRadius.control))
                        .background(extras.secondaryContainer),
                )
            }
        } else {
            LicensePlate(value = driver.plate, size = 40.sp)
            Spacer(modifier = Modifier.height(FahrSpace.item))
            Text(
                text = driver.car,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = t.rated(driver.name, driver.rating),
                style = MaterialTheme.typography.bodyMedium,
                color = extras.mutedForeground,
            )
        }

        Spacer(modifier = Modifier.height(FahrSpace.group))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom,
        ) {
            Column {
                Text(
                    text = t.receiptTariffLabel(ride.tariffMode, ride.nightTariff),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = t.vatHint(ride.vatRate),
                    style = MaterialTheme.typography.bodySmall,
                    color = extras.mutedForeground,
                )
            }
            Text(
                text = formatEuro(ride.cents),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }

        if (!searching) {
            Spacer(modifier = Modifier.height(FahrSpace.inset))
            Button(
                onClick = onMessageDriver,
                shape = RoundedCornerShape(FahrRadius.control),
                colors = ButtonDefaults.buttonColors(
                    containerColor = extras.signFill,
                    contentColor = extras.signInk,
                ),
                modifier = Modifier
                    .testTag("message_driver_button")
                    .fillMaxWidth()
                    .heightIn(min = 52.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.ChatBubbleOutline,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.size(FahrSpace.stack))
                Text(
                    text = messageDriverLabel,
                    style = MaterialTheme.typography.titleLarge,
                )
            }
        }

        if (ride.phase != RidePhase.ONBOARD) {
            Spacer(modifier = Modifier.height(FahrSpace.item))
            Button(
                onClick = onCancel,
                shape = RoundedCornerShape(FahrRadius.control),
                colors = ButtonDefaults.buttonColors(
                    containerColor = extras.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.error,
                ),
                border = BorderStroke(0.dp, Color.Transparent),
                modifier = Modifier
                    .testTag("cancel_ride_button")
                    .fillMaxWidth()
                    .heightIn(min = 52.dp),
            ) {
                Text(
                    text = t.cancelRide,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                )
            }
        }
    }
}
