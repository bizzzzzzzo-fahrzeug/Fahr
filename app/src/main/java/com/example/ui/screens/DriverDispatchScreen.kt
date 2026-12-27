package com.example.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.AppState
import com.example.data.DriverJob
import com.example.data.RideKind
import com.example.data.RidePhase
import com.example.data.currentPickup
import com.example.data.formatEuro
import com.example.data.formatKm
import com.example.data.mapbox.GeoPoint
import com.example.data.mapbox.MapboxClient
import com.example.data.mapbox.MapboxConfig
import com.example.data.mapbox.MapboxMath
import com.example.data.rideName
import com.example.data.roleStringsFor
import com.example.data.stringsFor
import com.example.ui.components.RoofSign
import com.example.ui.components.rememberAsyncDrawableBitmap
import com.example.ui.theme.FahrRadius
import com.example.ui.theme.FahrSpace
import com.example.ui.theme.LocalFahrExtras
import kotlinx.coroutines.launch
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.roundToInt

@Composable
fun DriverDispatchScreen(
    state: AppState,
    mapboxClient: MapboxClient,
    onSetOnline: (Boolean) -> Unit,
    onSelectRequest: (String) -> Unit,
    onToggleShowAllRegions: () -> Unit,
    onAcceptRequest: (String) -> Unit,
    onDeclineRequest: (String) -> Unit,
    onMarkPickedUp: () -> Unit,
    onCompleteRide: () -> Unit,
    onMessageRider: (rideId: String, riderName: String) -> Unit,
    onConfirmReturnedToBase: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val t = stringsFor(state.lang)
    val r = roleStringsFor(state.lang)
    val extras = LocalFahrExtras.current
    val haptics = LocalHapticFeedback.current
    val profile = state.profile
    val fallbackRes = if (extras.isDark) R.drawable.map_dark else R.drawable.map_light
    val fallbackBitmap by rememberAsyncDrawableBitmap(resId = fallbackRes, sampleSize = 2)
    val density = LocalDensity.current

    val driverCenter = remember(profile?.driverLat, profile?.driverLng, state.pickupOverride) {
        val base = state.currentPickup()
        GeoPoint(profile?.driverLat ?: base.lat, profile?.driverLng ?: base.lng)
    }
    var viewportSize by remember { mutableStateOf(IntSize(1080, 900)) }
    var centerLat by remember { mutableDoubleStateOf(driverCenter.lat) }
    var centerLng by remember { mutableDoubleStateOf(driverCenter.lng) }
    var zoom by remember { mutableDoubleStateOf(13.2) }
    var userPanned by remember { mutableStateOf(false) }

    val activeJob = state.activeDriverRide
    val focusedJob = activeJob ?: state.request
    val openRequests = state.openRequests
    val showReturnBanner = profile != null &&
        profile.returningToBase &&
        profile.fleetKind() != RideKind.TAXI &&
        state.flags.rueckkehrpflichtEnabled

    LaunchedEffect(focusedJob?.id, driverCenter.lat, driverCenter.lng, viewportSize.width, viewportSize.height) {
        if (focusedJob != null && viewportSize.width > 0 && viewportSize.height > 0 && !userPanned) {
            val pts = listOf(
                GeoPoint(focusedJob.pickupLat, focusedJob.pickupLng),
                GeoPoint(focusedJob.destLat, focusedJob.destLng),
            )
            val (fitCenter, fitZoom) = MapboxMath.fitBounds(
                points = pts,
                viewportWidthPx = viewportSize.width.toFloat(),
                viewportHeightPx = viewportSize.height.toFloat(),
                paddingFactor = 0.62,
            )
            centerLat = fitCenter.lat
            centerLng = fitCenter.lng
            zoom = fitZoom.coerceIn(10.5, 14.5)
        } else if (!userPanned) {
            centerLat = driverCenter.lat
            centerLng = driverCenter.lng
            zoom = 13.2
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        // Live interactive Mapbox dispatch surface
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clipToBounds()
                .onSizeChanged { viewportSize = it },
        ) {
            if (fallbackBitmap != null) {
                Image(
                    bitmap = fallbackBitmap!!,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            if (MapboxConfig.isConfigured) {
                DriverTileMap(
                    centerLat = centerLat,
                    centerLng = centerLng,
                    zoom = zoom,
                    darkTheme = extras.isDark,
                    driverPos = driverCenter,
                    focusedJob = focusedJob,
                    viewportSize = viewportSize,
                    mapboxClient = mapboxClient,
                    onPanZoom = { panOffset, zoomDelta ->
                        val worldPx = MapboxMath.worldSizePx(zoom)
                        val (wx, wy) = MapboxMath.latLngToWorld(centerLat, centerLng)
                        val nextZoom = (zoom + ln(zoomDelta.toDouble()) / ln(2.0))
                            .coerceIn(MapboxMath.MIN_ZOOM, MapboxMath.MAX_ZOOM)
                        val nextCenter = MapboxMath.worldToLatLng(
                            worldX = wx - panOffset.x / worldPx,
                            worldY = wy - panOffset.y / worldPx,
                        )
                        centerLat = nextCenter.lat
                        centerLng = nextCenter.lng
                        zoom = nextZoom
                        userPanned = true
                    },
                )
            }

            // Interactive map pins for all open ride requests
            if (state.online && activeJob == null && openRequests.isNotEmpty() && viewportSize.width > 0) {
                val worldPx = MapboxMath.worldSizePx(zoom)
                val (cWx, cWy) = MapboxMath.latLngToWorld(centerLat, centerLng)
                val cPxX = cWx * worldPx
                val cPxY = cWy * worldPx
                val halfW = viewportSize.width / 2.0
                val halfH = viewportSize.height / 2.0

                openRequests.forEach { job ->
                    val (wx, wy) = MapboxMath.latLngToWorld(job.pickupLat, job.pickupLng)
                    val sx = (wx * worldPx - cPxX + halfW).toFloat()
                    val sy = (wy * worldPx - cPxY + halfH).toFloat()
                    if (sx in -100f..(viewportSize.width + 100f) && sy in -100f..(viewportSize.height + 100f)) {
                        val isSelected = job.id == state.selectedRequestId
                        val offsetX = (sx - with(density) { 42.dp.toPx() }).roundToInt()
                        val offsetY = (sy - with(density) { 24.dp.toPx() }).roundToInt()
                        Surface(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                userPanned = false
                                onSelectRequest(job.id)
                            },
                            shape = RoundedCornerShape(16.dp),
                            color = if (isSelected) extras.signFill else extras.cardContainer,
                            border = BorderStroke(
                                width = if (isSelected) 2.5.dp else 1.dp,
                                color = if (isSelected) extras.signInk else MaterialTheme.colorScheme.outline,
                            ),
                            shadowElevation = 6.dp,
                            modifier = Modifier
                                .testTag("dispatch_pin_${job.id}")
                                .offset { IntOffset(offsetX, offsetY) }
                                .heightIn(min = 48.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.LocationOn,
                                    contentDescription = null,
                                    tint = if (isSelected) extras.signInk else MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = formatEuro(job.cents),
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = if (isSelected) extras.signInk else MaterialTheme.colorScheme.onBackground,
                                )
                            }
                        }
                    }
                }
            }

            // Bottom subtle gradient into control panel
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, MaterialTheme.colorScheme.background),
                        ),
                    ),
            )

            // Top overlay: RoofSign + Online toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(horizontal = FahrSpace.margin, vertical = FahrSpace.stack),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RoofSign(size = 16.sp)

                Surface(
                    shape = CircleShape,
                    color = extras.cardContainer.copy(alpha = 0.95f),
                    border = extras.depthBorder,
                    shadowElevation = 4.dp,
                ) {
                    Row(
                        modifier = Modifier.padding(start = 12.dp, end = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = if (state.online) t.driveOnline else "Offline",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Switch(
                            checked = state.online,
                            onCheckedChange = { online ->
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSetOnline(online)
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = extras.signInk,
                                checkedTrackColor = extras.signFill,
                            ),
                            modifier = Modifier.testTag("driver_online_switch"),
                        )
                    }
                }
            }

            // Recenter button
            Surface(
                shape = CircleShape,
                color = extras.cardContainer.copy(alpha = 0.94f),
                border = extras.depthBorder,
                shadowElevation = 4.dp,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = FahrSpace.margin, bottom = FahrSpace.item),
            ) {
                IconButton(
                    onClick = {
                        userPanned = false
                        centerLat = driverCenter.lat
                        centerLng = driverCenter.lng
                        zoom = 13.2
                    },
                    modifier = Modifier
                        .testTag("dispatch_recenter_button")
                        .semantics { contentDescription = t.mapLocationA11y },
                ) {
                    Icon(
                        imageVector = Icons.Outlined.MyLocation,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onBackground,
                    )
                }
            }
        }

        // Bottom Dispatch Sheet
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = FahrSpace.margin, vertical = FahrSpace.item),
                verticalArrangement = Arrangement.spacedBy(FahrSpace.item),
            ) {
                if (showReturnBanner) {
                    Card(
                        shape = RoundedCornerShape(FahrRadius.card),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(FahrSpace.inset),
                            verticalArrangement = Arrangement.spacedBy(FahrSpace.stack),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(FahrSpace.stack),
                            ) {
                                Icon(Icons.Outlined.Home, contentDescription = null)
                                Text(t.driveReturnBannerTitle, style = MaterialTheme.typography.titleMedium)
                            }
                            Text(
                                text = t.driveReturnBannerDetail(profile?.homeBase?.ifBlank { "Betriebssitz" } ?: "Betriebssitz"),
                                style = MaterialTheme.typography.bodyMedium,
                                color = extras.mutedForeground,
                            )
                            Button(
                                onClick = onConfirmReturnedToBase,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp),
                            ) {
                                Text(t.driveReturnConfirm)
                            }
                        }
                    }
                }

                when {
                    activeJob != null -> ActiveDriverJobCard(
                        job = activeJob,
                        phase = state.activeDriverRidePhase,
                        onMessageRider = { onMessageRider(activeJob.id, activeJob.riderName.ifBlank { "Fahrgast" }) },
                        onAdvance = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            if (state.activeDriverRidePhase == RidePhase.ONBOARD) onCompleteRide() else onMarkPickedUp()
                        },
                        lang = state.lang,
                    )

                    !state.online -> Card(
                        shape = RoundedCornerShape(FahrRadius.card),
                        colors = CardDefaults.cardColors(containerColor = extras.cardContainer),
                        border = extras.depthBorder,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(FahrSpace.inset),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = r.dispatchOfflineTitle,
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                            Text(
                                text = r.dispatchOfflineDetail,
                                style = MaterialTheme.typography.bodyMedium,
                                color = extras.mutedForeground,
                            )
                        }
                    }

                    openRequests.isEmpty() -> Card(
                        shape = RoundedCornerShape(FahrRadius.card),
                        colors = CardDefaults.cardColors(containerColor = extras.cardContainer),
                        border = extras.depthBorder,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(FahrSpace.inset),
                            verticalArrangement = Arrangement.spacedBy(FahrSpace.stack),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(FahrSpace.item),
                            ) {
                                CircularProgressIndicator(
                                    color = MaterialTheme.colorScheme.onBackground,
                                    strokeWidth = 2.5.dp,
                                    modifier = Modifier.size(22.dp),
                                )
                                Column {
                                    Text(
                                        text = r.dispatchNoRequestsTitle,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onBackground,
                                    )
                                    Text(
                                        text = if (state.outOfRangeRequestCount > 0) {
                                            r.dispatchOutOfRangeHint(state.outOfRangeRequestCount)
                                        } else {
                                            r.dispatchNoRequestsDetail
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = extras.mutedForeground,
                                    )
                                }
                            }
                            if (state.outOfRangeRequestCount > 0) {
                                OutlinedButton(
                                    onClick = {
                                        userPanned = false
                                        onToggleShowAllRegions()
                                    },
                                    shape = RoundedCornerShape(FahrRadius.control),
                                    modifier = Modifier
                                        .testTag("dispatch_show_all_regions_button")
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp),
                                ) {
                                    Text(r.dispatchShowAllRegions)
                                }
                            }
                        }
                    }

                    else -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = r.dispatchOpenCount(openRequests.size),
                                style = MaterialTheme.typography.labelLarge,
                                color = extras.mutedForeground,
                            )
                            if (state.showAllRegions || state.outOfRangeRequestCount > 0) {
                                FilterChip(
                                    selected = state.showAllRegions,
                                    onClick = {
                                        userPanned = false
                                        onToggleShowAllRegions()
                                    },
                                    label = {
                                        Text(
                                            if (state.showAllRegions) r.dispatchNearbyOnly else r.dispatchShowAllRegions,
                                        )
                                    },
                                    modifier = Modifier
                                        .testTag("dispatch_region_filter_chip")
                                        .heightIn(min = 48.dp),
                                )
                            }
                        }
                        if (openRequests.size > 1) {
                            LazyRow(
                                contentPadding = PaddingValues(vertical = 2.dp),
                                horizontalArrangement = Arrangement.spacedBy(FahrSpace.stack),
                            ) {
                                items(openRequests, key = { it.id }) { req ->
                                    FilterChip(
                                        selected = req.id == state.selectedRequestId,
                                        onClick = {
                                            userPanned = false
                                            onSelectRequest(req.id)
                                        },
                                        label = { Text("${req.to} · ${formatEuro(req.cents)}") },
                                        modifier = Modifier.heightIn(min = 48.dp),
                                    )
                                }
                            }
                        }
                        val selected = state.request ?: openRequests.first()
                        OpenRequestCard(
                            job = selected,
                            lang = state.lang,
                            onSkip = { onDeclineRequest(selected.id) },
                            onAccept = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onAcceptRequest(selected.id)
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ActiveDriverJobCard(
    job: DriverJob,
    phase: RidePhase,
    lang: com.example.data.Lang,
    onMessageRider: () -> Unit,
    onAdvance: () -> Unit,
) {
    val t = stringsFor(lang)
    val r = roleStringsFor(lang)
    val extras = LocalFahrExtras.current

    Card(
        shape = RoundedCornerShape(FahrRadius.card),
        colors = CardDefaults.cardColors(containerColor = extras.signFill),
        modifier = Modifier
            .testTag("active_driver_ride_card")
            .fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(FahrSpace.inset),
            verticalArrangement = Arrangement.spacedBy(FahrSpace.stack),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = t.driveActiveTrip,
                    style = MaterialTheme.typography.labelLarge,
                    color = extras.signInk,
                )
                Text(
                    text = r.dispatchRiderLabel(job.riderName.ifBlank { "Fahrgast" }),
                    style = MaterialTheme.typography.labelMedium,
                    color = extras.signInk,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = job.to,
                        style = MaterialTheme.typography.headlineSmall,
                        color = extras.signInk,
                    )
                    Text(
                        text = t.driveFromKm(job.from, formatKm(job.km)),
                        style = MaterialTheme.typography.bodyMedium,
                        color = extras.signInk,
                    )
                }
                Text(
                    text = formatEuro(job.cents),
                    style = MaterialTheme.typography.headlineMedium,
                    color = extras.signInk,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(FahrSpace.stack),
            ) {
                OutlinedButton(
                    onClick = onMessageRider,
                    shape = RoundedCornerShape(FahrRadius.control),
                    border = BorderStroke(1.5.dp, extras.signInk),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = extras.signInk),
                    modifier = Modifier
                        .testTag("message_rider_button")
                        .weight(1f)
                        .heightIn(min = 52.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ChatBubbleOutline,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(r.dispatchMessageRider, maxLines = 1)
                }
                Button(
                    onClick = onAdvance,
                    shape = RoundedCornerShape(FahrRadius.control),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = extras.signInk,
                        contentColor = extras.signFill,
                    ),
                    modifier = Modifier
                        .testTag("advance_driver_ride_button")
                        .weight(1.2f)
                        .heightIn(min = 52.dp),
                ) {
                    Text(
                        text = if (phase == RidePhase.ONBOARD) t.driveCompleteRide else t.drivePickedUp,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun OpenRequestCard(
    job: DriverJob,
    lang: com.example.data.Lang,
    onSkip: () -> Unit,
    onAccept: () -> Unit,
) {
    val t = stringsFor(lang)
    val r = roleStringsFor(lang)
    val extras = LocalFahrExtras.current

    Card(
        shape = RoundedCornerShape(FahrRadius.card),
        colors = CardDefaults.cardColors(containerColor = extras.signFill),
        modifier = Modifier
            .testTag("incoming_request_card")
            .fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(FahrSpace.inset),
            verticalArrangement = Arrangement.spacedBy(FahrSpace.stack),
        ) {
            Text(
                text = "${t.driveNewRequest} · ${rideName(job.kind)} · ${job.riderName.ifBlank { "Fahrgast" }}",
                style = MaterialTheme.typography.labelLarge,
                color = extras.signInk,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = job.to,
                        style = MaterialTheme.typography.headlineSmall,
                        color = extras.signInk,
                    )
                    Text(
                        text = t.driveFromKm(job.from, formatKm(job.km)),
                        style = MaterialTheme.typography.bodyMedium,
                        color = extras.signInk,
                    )
                }
                Text(
                    text = formatEuro(job.cents),
                    style = MaterialTheme.typography.headlineMedium,
                    color = extras.signInk,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(FahrSpace.item),
            ) {
                OutlinedButton(
                    onClick = onSkip,
                    shape = RoundedCornerShape(FahrRadius.control),
                    border = BorderStroke(2.dp, extras.signInk),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = extras.signInk),
                    modifier = Modifier
                        .testTag("decline_request_button")
                        .weight(1f)
                        .heightIn(min = 52.dp),
                ) {
                    Text(r.dispatchSkip, style = MaterialTheme.typography.titleLarge)
                }
                Button(
                    onClick = onAccept,
                    shape = RoundedCornerShape(FahrRadius.control),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = extras.signInk,
                        contentColor = extras.signFill,
                    ),
                    modifier = Modifier
                        .testTag("accept_request_button")
                        .weight(1.2f)
                        .heightIn(min = 52.dp),
                ) {
                    Text(t.driveAccept, style = MaterialTheme.typography.titleLarge)
                }
            }
        }
    }
}

@Composable
private fun DriverTileMap(
    centerLat: Double,
    centerLng: Double,
    zoom: Double,
    darkTheme: Boolean,
    driverPos: GeoPoint,
    focusedJob: DriverJob?,
    viewportSize: IntSize,
    mapboxClient: MapboxClient,
    onPanZoom: (pan: Offset, zoomChange: Float) -> Unit,
) {
    val extras = LocalFahrExtras.current
    val loadedTiles = remember { mutableStateMapOf<String, ImageBitmap>() }
    val tileZoom = zoom.roundToInt().coerceIn(9, 17)
    val tileCount = MapboxMath.tileCountForZoom(tileZoom)
    val worldPx = MapboxMath.worldSizePx(zoom)
    val tileDisplaySize = worldPx / tileCount.toDouble()
    val (cWx, cWy) = MapboxMath.latLngToWorld(centerLat, centerLng)
    val cPxX = cWx * worldPx
    val cPxY = cWy * worldPx
    val halfW = viewportSize.width / 2.0
    val halfH = viewportSize.height / 2.0

    val minTileX = floor((cPxX - halfW) / tileDisplaySize).toInt()
    val maxTileX = ceil((cPxX + halfW) / tileDisplaySize).toInt()
    val minTileY = floor((cPxY - halfH) / tileDisplaySize).toInt().coerceAtLeast(0)
    val maxTileY = ceil((cPxY + halfH) / tileDisplaySize).toInt().coerceAtMost(tileCount - 1)

    LaunchedEffect(tileZoom, minTileX, maxTileX, minTileY, maxTileY, darkTheme) {
        withFrameNanos { }
        for (ty in minTileY..maxTileY) {
            for (tx in minTileX..maxTileX) {
                val safeX = MapboxMath.wrapTileX(tx, tileZoom)
                val key = "${if (darkTheme) "d" else "l"}_${tileZoom}_${safeX}_$ty"
                if (loadedTiles.containsKey(key)) continue
                val cached = mapboxClient.cachedTile(key)
                if (cached != null) {
                    loadedTiles[key] = cached.asImageBitmap()
                } else {
                    launch {
                        mapboxClient.fetchTile(tileZoom, safeX, ty, darkTheme)?.let {
                            loadedTiles[key] = it.asImageBitmap()
                        }
                    }
                }
            }
        }
    }

    fun toScreen(lat: Double, lng: Double): Offset {
        val (wx, wy) = MapboxMath.latLngToWorld(lat, lng)
        return Offset(
            x = (wx * worldPx - cPxX + halfW).toFloat(),
            y = (wy * worldPx - cPxY + halfH).toFloat(),
        )
    }

    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(zoom) {
                detectTransformGestures { _, pan, zoomChange, _ ->
                    onPanZoom(pan, zoomChange)
                }
            },
    ) {
        val tileSizeInt = ceil(tileDisplaySize).toInt() + 1
        for (ty in minTileY..maxTileY) {
            for (tx in minTileX..maxTileX) {
                val safeX = MapboxMath.wrapTileX(tx, tileZoom)
                val key = "${if (darkTheme) "d" else "l"}_${tileZoom}_${safeX}_$ty"
                val bmp = loadedTiles[key] ?: continue
                val left = (tx * tileDisplaySize - cPxX + halfW).roundToInt()
                val top = (ty * tileDisplaySize - cPxY + halfH).roundToInt()
                drawImage(
                    image = bmp,
                    dstOffset = IntOffset(left, top),
                    dstSize = IntSize(tileSizeInt, tileSizeInt),
                )
            }
        }

        // Line for focused/active ride
        if (focusedJob != null) {
            val start = toScreen(focusedJob.pickupLat, focusedJob.pickupLng)
            val end = toScreen(focusedJob.destLat, focusedJob.destLng)
            val path = Path().apply {
                moveTo(start.x, start.y)
                lineTo(end.x, end.y)
            }
            drawPath(path, color = extras.signInk, style = Stroke(width = 10f, cap = StrokeCap.Round))
            drawPath(path, color = extras.signFill, style = Stroke(width = 6f, cap = StrokeCap.Round))
            drawCircle(color = extras.signInk, radius = 14f, center = end)
            drawCircle(color = extras.signFill, radius = 8f, center = end)
        }

        // Driver current location dot
        val driverPt = toScreen(driverPos.lat, driverPos.lng)
        drawCircle(color = Color(0xFF0A3A9C).copy(alpha = 0.25f), radius = 30f, center = driverPt)
        drawCircle(color = Color.White, radius = 14f, center = driverPt)
        drawCircle(color = Color(0xFF0A3A9C), radius = 10f, center = driverPt)
    }
}
