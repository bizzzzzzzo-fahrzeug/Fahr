package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.NearMe
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.DriverJob
import com.example.data.Lang
import com.example.data.formatEuro
import com.example.data.formatKm
import com.example.ui.theme.FahrRadius
import com.example.ui.theme.FahrSpace
import com.example.ui.theme.LocalFahrExtras
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

data class PositionedRidePin(
    val job: DriverJob,
    val xPx: Float,
    val yPx: Float,
    val distanceKm: Double,
)

/**
 * Fans out pins that overlap in screen space (e.g. multiple riders booking from the same station
 * or street) so every available ride pin remains clearly visible and independently tappable.
 */
fun spreadOverlappingPins(
    rawPins: List<PositionedRidePin>,
    overlapThresholdPx: Float,
    spreadRadiusPx: Float,
): List<PositionedRidePin> {
    if (rawPins.size <= 1) return rawPins
    val used = BooleanArray(rawPins.size)
    val result = ArrayList<PositionedRidePin>(rawPins.size)

    for (i in rawPins.indices) {
        if (used[i]) continue
        val anchor = rawPins[i]
        val group = mutableListOf(anchor)
        used[i] = true
        for (j in i + 1 until rawPins.size) {
            if (used[j]) continue
            val candidate = rawPins[j]
            if (hypot(candidate.xPx - anchor.xPx, candidate.yPx - anchor.yPx) < overlapThresholdPx) {
                group.add(candidate)
                used[j] = true
            }
        }
        if (group.size == 1) {
            result.add(anchor)
        } else {
            val step = (2.0 * PI) / group.size
            group.forEachIndexed { idx, pin ->
                val angle = -PI / 2.0 + idx * step
                result.add(
                    pin.copy(
                        xPx = pin.xPx + (cos(angle) * spreadRadiusPx).toFloat(),
                        yPx = pin.yPx + (sin(angle) * spreadRadiusPx).toFloat(),
                    ),
                )
            }
        }
    }
    return result
}

/** Compact selectable card used in the driver map's horizontal ride picker. */
@Composable
fun NearbyRideOptionCard(
    job: DriverJob,
    pickupDistanceKm: Double,
    isSelected: Boolean,
    isNearest: Boolean,
    lang: Lang,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extras = LocalFahrExtras.current
    val nearestLabel = if (lang == Lang.DE) "Nächste" else "Nearest"
    val pickupAwayLabel = if (lang == Lang.DE) {
        "${formatKm(pickupDistanceKm)} entfernt"
    } else {
        "${formatKm(pickupDistanceKm)} away"
    }

    Card(
        onClick = onClick,
        shape = RoundedCornerShape(FahrRadius.control),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) extras.signFill.copy(alpha = 0.22f) else extras.cardContainer,
        ),
        border = BorderStroke(
            width = if (isSelected) 2.dp else 1.dp,
            color = if (isSelected) extras.signFill else MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = modifier
            .testTag("dispatch_card_${job.id}")
            .width(196.dp)
            .heightIn(min = 92.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = formatEuro(job.cents),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Surface(
                    shape = CircleShape,
                    color = extras.approachRoute.copy(alpha = if (isNearest) 0.22f else 0.14f),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(extras.approachRoute),
                        )
                        Text(
                            text = if (isNearest) nearestLabel else formatKm(pickupDistanceKm),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = extras.approachRoute,
                            maxLines = 1,
                        )
                    }
                }
            }

            Text(
                text = job.to,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(FahrSpace.inline),
            ) {
                Icon(
                    imageVector = Icons.Outlined.NearMe,
                    contentDescription = null,
                    tint = extras.mutedForeground,
                    modifier = Modifier.size(12.dp),
                )
                Text(
                    text = "${job.from} · $pickupAwayLabel",
                    style = MaterialTheme.typography.labelSmall,
                    color = extras.mutedForeground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
