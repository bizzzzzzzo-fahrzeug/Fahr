package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.FahrStrings
import com.example.data.Place
import com.example.data.mapbox.GeoPoint
import com.example.data.mapbox.MapboxClient
import com.example.data.mapbox.MapboxConfig
import com.example.data.mapbox.MapboxMath
import com.example.data.mapbox.MapboxRoute
import com.example.ui.theme.FahrSpace
import com.example.ui.theme.LocalFahrExtras
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Interactive Mapbox tile map backed by Mapbox Static Tiles API v1 (`streets-v12` /
 * `navigation-night-v1`), with live Directions v5 route polyline, animated car position,
 * pinch/pan gestures, zoom/recenter controls, and seamless fallback to the bundled Berlin
 * artwork whenever MAPBOX_PUBLIC_TOKEN is not yet configured.
 */
@Composable
fun FahrMap(
    tall: Boolean,
    pickup: Place,
    destination: Place?,
    route: MapboxRoute?,
    isRouteLoading: Boolean,
    driverProgress: Float?,
    driverGeoPoint: GeoPoint? = null,
    mapboxClient: MapboxClient,
    t: FahrStrings,
    onToggleLang: () -> Unit,
    onOpenAccount: (() -> Unit)? = null,
    onRequestLocation: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extras = LocalFahrExtras.current
    val bgColor = MaterialTheme.colorScheme.background
    val targetHeight = if (tall) 330.dp else 240.dp
    val animatedHeight by animateDpAsState(
        targetValue = targetHeight,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "map_band_height",
    )

    val useLiveMap = MapboxConfig.isConfigured
    var viewportSize by remember { mutableStateOf(IntSize(1080, 660)) }
    var centerLat by remember { mutableDoubleStateOf(pickup.lat) }
    var centerLng by remember { mutableDoubleStateOf(pickup.lng) }
    var zoom by remember { mutableDoubleStateOf(13.8) }
    var userPanned by remember { mutableStateOf(false) }

    // Fit camera cleanly whenever pickup, destination, or route changes.
    LaunchedEffect(pickup.lat, pickup.lng, destination?.id, route?.points?.size, viewportSize.width, viewportSize.height) {
        if (destination != null && viewportSize.width > 0 && viewportSize.height > 0) {
            val fitPoints = when {
                route != null && route.points.size >= 2 -> route.points
                else -> listOf(GeoPoint(pickup.lat, pickup.lng), GeoPoint(destination.lat, destination.lng))
            }
            val (fitCenter, fitZoom) = MapboxMath.fitBounds(
                points = fitPoints,
                viewportWidthPx = viewportSize.width.toFloat(),
                viewportHeightPx = viewportSize.height.toFloat(),
                paddingFactor = 0.56,
            )
            centerLat = fitCenter.lat
            centerLng = fitCenter.lng
            zoom = fitZoom
            userPanned = false
        } else if (!userPanned) {
            centerLat = pickup.lat
            centerLng = pickup.lng
            zoom = 13.8
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(animatedHeight)
            .clipToBounds()
            .onSizeChanged { viewportSize = it }
            .semantics { contentDescription = t.mapLabel },
    ) {
        // Fallback / backdrop artwork decoded off the main thread so the map never stalls frames
        val fallbackRes = if (extras.isDark) R.drawable.map_dark else R.drawable.map_light
        val fallbackBitmap by rememberAsyncDrawableBitmap(resId = fallbackRes, sampleSize = 2)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(bgColor),
        ) {
            fallbackBitmap?.let { bitmap ->
                Image(
                    bitmap = bitmap,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        if (useLiveMap) {
            LiveMapboxCanvas(
                centerLat = centerLat,
                centerLng = centerLng,
                zoom = zoom,
                darkTheme = extras.isDark,
                pickup = pickup,
                destination = destination,
                route = route,
                driverProgress = driverProgress,
                driverGeoPoint = driverGeoPoint,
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
        } else {
            // Static centered pickup pin when preview map artwork is active
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(extras.signFill)
                    .border(3.dp, extras.signInk, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(extras.signInk),
                )
            }
        }

        // Bottom vertical fade into the screen background
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, bgColor),
                    ),
                ),
        )

        // Top overlay: RoofSign left, Language switcher pill right
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = FahrSpace.margin, vertical = FahrSpace.stack),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RoofSign(size = 17.sp)

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(FahrSpace.stack),
            ) {
                Surface(
                    onClick = onToggleLang,
                    shape = CircleShape,
                    color = extras.cardContainer,
                    border = extras.depthBorder,
                    shadowElevation = extras.cardElevation,
                    modifier = Modifier
                        .testTag("language_toggle_button")
                        .heightIn(min = 48.dp)
                        .semantics { contentDescription = t.otherLangA11y },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = FahrSpace.item),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(FahrSpace.inline),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Public,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = t.otherLangName,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                }

                if (onOpenAccount != null) {
                    Surface(
                        shape = CircleShape,
                        color = extras.cardContainer,
                        border = extras.depthBorder,
                        shadowElevation = extras.cardElevation,
                    ) {
                        IconButton(
                            onClick = onOpenAccount,
                            modifier = Modifier
                                .testTag("account_menu_button")
                                .semantics { contentDescription = t.accountA11y },
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AccountCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }
            }
        }

        // Route loading indicator chip
        if (useLiveMap && isRouteLoading && destination != null) {
            Surface(
                shape = CircleShape,
                color = extras.cardContainer.copy(alpha = 0.94f),
                border = extras.depthBorder,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = FahrSpace.margin, bottom = FahrSpace.group),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = FahrSpace.item, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(FahrSpace.stack),
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = t.mapRouteLoading,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                }
            }
        }

        // Subtle attribution / preview indicator
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = extras.cardContainer.copy(alpha = 0.85f),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = FahrSpace.margin, bottom = if (tall) 28.dp else 10.dp),
        ) {
            Text(
                text = if (useLiveMap) "© Mapbox © OpenStreetMap" else t.mapPreviewBadge,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                color = extras.mutedForeground,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }

        // Map controls (Zoom in/out + My Location) on the right edge
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = FahrSpace.item, bottom = if (tall) 28.dp else 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (useLiveMap) {
                Surface(
                    shape = CircleShape,
                    color = extras.cardContainer.copy(alpha = 0.92f),
                    border = extras.depthBorder,
                    shadowElevation = extras.cardElevation,
                ) {
                    IconButton(
                        onClick = {
                            zoom = (zoom + 1.0).coerceAtMost(MapboxMath.MAX_ZOOM)
                            userPanned = true
                        },
                        modifier = Modifier
                            .testTag("map_zoom_in_button")
                            .semantics { contentDescription = t.mapZoomInA11y },
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                Surface(
                    shape = CircleShape,
                    color = extras.cardContainer.copy(alpha = 0.92f),
                    border = extras.depthBorder,
                    shadowElevation = extras.cardElevation,
                ) {
                    IconButton(
                        onClick = {
                            zoom = (zoom - 1.0).coerceAtLeast(MapboxMath.MIN_ZOOM)
                            userPanned = true
                        },
                        modifier = Modifier
                            .testTag("map_zoom_out_button")
                            .semantics { contentDescription = t.mapZoomOutA11y },
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Remove,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
            Surface(
                shape = CircleShape,
                color = extras.cardContainer.copy(alpha = 0.92f),
                border = extras.depthBorder,
                shadowElevation = extras.cardElevation,
            ) {
                IconButton(
                    onClick = {
                        userPanned = false
                        centerLat = pickup.lat
                        centerLng = pickup.lng
                        zoom = 13.8
                        onRequestLocation()
                    },
                    modifier = Modifier
                        .testTag("map_my_location_button")
                        .semantics { contentDescription = t.mapLocationA11y },
                ) {
                    Icon(
                        imageVector = Icons.Outlined.MyLocation,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun LiveMapboxCanvas(
    centerLat: Double,
    centerLng: Double,
    zoom: Double,
    darkTheme: Boolean,
    pickup: Place,
    destination: Place?,
    route: MapboxRoute?,
    driverProgress: Float?,
    driverGeoPoint: GeoPoint?,
    viewportSize: IntSize,
    mapboxClient: MapboxClient,
    onPanZoom: (pan: Offset, zoomChange: Float) -> Unit,
) {
    val extras = LocalFahrExtras.current
    val loadedTiles = remember { mutableStateMapOf<String, ImageBitmap>() }
    val tileZoom = zoom.roundToInt().coerceIn(9, 17)

    // Smoothly recompute visible tile coordinates for the current camera
    val tileCount = MapboxMath.tileCountForZoom(tileZoom)
    val worldPx = MapboxMath.worldSizePx(zoom)
    val tileDisplaySize = (worldPx / tileCount.toDouble())
    val (centerWx, centerWy) = MapboxMath.latLngToWorld(centerLat, centerLng)
    val centerWorldPxX = centerWx * worldPx
    val centerWorldPxY = centerWy * worldPx
    val halfW = viewportSize.width / 2.0
    val halfH = viewportSize.height / 2.0

    val minTileX = floor((centerWorldPxX - halfW) / tileDisplaySize).toInt()
    val maxTileX = ceil((centerWorldPxX + halfW) / tileDisplaySize).toInt()
    val minTileY = floor((centerWorldPxY - halfH) / tileDisplaySize).toInt().coerceAtLeast(0)
    val maxTileY = ceil((centerWorldPxY + halfH) / tileDisplaySize).toInt().coerceAtMost(tileCount - 1)

    // Wait for first frame commit, then fetch missing tiles in parallel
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
                        val fetched = mapboxClient.fetchTile(tileZoom, safeX, ty, darkTheme)
                        if (fetched != null) {
                            loadedTiles[key] = fetched.asImageBitmap()
                        }
                    }
                }
            }
        }
    }

    // Periodically tick progress when a ride is active to move the car smoothly
    var animTick by remember { mutableStateOf(0f) }
    LaunchedEffect(driverProgress != null) {
        if (driverProgress != null) {
            while (true) {
                animTick = (animTick + 0.01f) % 1f
                delay(120L)
            }
        }
    }

    fun toScreen(lat: Double, lng: Double): Offset {
        val (wx, wy) = MapboxMath.latLngToWorld(lat, lng)
        return Offset(
            x = (wx * worldPx - centerWorldPxX + halfW).toFloat(),
            y = (wy * worldPx - centerWorldPxY + halfH).toFloat(),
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
        val tileDrawSize = ceil(tileDisplaySize).toInt() + 1
        for (ty in minTileY..maxTileY) {
            for (tx in minTileX..maxTileX) {
                val safeX = MapboxMath.wrapTileX(tx, tileZoom)
                val key = "${if (darkTheme) "d" else "l"}_${tileZoom}_${safeX}_$ty"
                val bmp = loadedTiles[key] ?: continue
                val left = (tx * tileDisplaySize - centerWorldPxX + halfW).roundToInt()
                val top = (ty * tileDisplaySize - centerWorldPxY + halfH).roundToInt()
                drawImage(
                    image = bmp,
                    dstOffset = IntOffset(left, top),
                    dstSize = IntSize(tileDrawSize, tileDrawSize),
                )
            }
        }

        // Route polyline from Mapbox Directions v5 (or dashed fallback line before route arrives)
        val routePoints = when {
            route != null && route.points.size >= 2 -> route.points
            destination != null -> listOf(
                GeoPoint(pickup.lat, pickup.lng),
                GeoPoint(destination.lat, destination.lng),
            )
            else -> emptyList()
        }

        if (routePoints.size >= 2) {
            val path = Path().apply {
                val first = toScreen(routePoints.first().lat, routePoints.first().lng)
                moveTo(first.x, first.y)
                for (i in 1 until routePoints.size) {
                    val pt = toScreen(routePoints[i].lat, routePoints[i].lng)
                    lineTo(pt.x, pt.y)
                }
            }
            // Dark casing under roof-sign yellow route for crisp readability on light and dark maps
            drawPath(
                path = path,
                color = extras.signInk,
                style = Stroke(
                    width = 14f,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                ),
            )
            drawPath(
                path = path,
                color = extras.signFill,
                style = Stroke(
                    width = 8f,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                ),
            )
        }

        // Pickup marker: yellow ring with black dot
        val pickupPos = toScreen(pickup.lat, pickup.lng)
        drawCircle(color = extras.signInk, radius = 15.dp.toPx(), center = pickupPos)
        drawCircle(color = extras.signFill, radius = 12.dp.toPx(), center = pickupPos)
        drawCircle(color = extras.signInk, radius = 4.dp.toPx(), center = pickupPos)

        // Destination marker: yellow square with black border
        if (destination != null) {
            val destPos = toScreen(destination.lat, destination.lng)
            val outer = 20.dp.toPx()
            val inner = 14.dp.toPx()
            drawRect(
                color = extras.signInk,
                topLeft = Offset(destPos.x - outer / 2f, destPos.y - outer / 2f),
                size = androidx.compose.ui.geometry.Size(outer, outer),
            )
            drawRect(
                color = extras.signFill,
                topLeft = Offset(destPos.x - inner / 2f, destPos.y - inner / 2f),
                size = androidx.compose.ui.geometry.Size(inner, inner),
            )
        }

        // Active ride live cab marker (prefers Firestore driver GPS coordinates)
        val liveCarGeo = driverGeoPoint ?: if (driverProgress != null && routePoints.size >= 2) {
            val effectiveProgress = (driverProgress + animTick * 0.0f).coerceIn(0f, 1f)
            MapboxMath.interpolateAlongRoute(routePoints, effectiveProgress)
        } else {
            null
        }
        if (liveCarGeo != null) {
            val carPos = toScreen(liveCarGeo.lat, liveCarGeo.lng)
            drawCircle(color = extras.signInk.copy(alpha = 0.25f), radius = 18.dp.toPx(), center = carPos)
            drawCircle(color = extras.signFill, radius = 11.dp.toPx(), center = carPos)
            drawCircle(color = extras.signInk, radius = 11.dp.toPx(), center = carPos, style = Stroke(width = 3.dp.toPx()))
            drawCircle(color = extras.signInk, radius = 3.5.dp.toPx(), center = carPos)
        }
    }
}
