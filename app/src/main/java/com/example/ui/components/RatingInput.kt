package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.ceil

/** Interactive 5-star rating bar supporting tap and horizontal drag scrubbing with spring pop feedback. */
@Composable
fun RatingInput(
    value: Int,
    onChange: (Int) -> Unit,
    accessibilityLabel: String,
    describe: (Int) -> String,
    modifier: Modifier = Modifier,
    max: Int = 5,
    starSize: Dp = 36.dp,
    tint: Color = MaterialTheme.colorScheme.onBackground,
) {
    val haptics = LocalHapticFeedback.current
    var rowWidthPx = remember { 1 }

    fun selectAtX(x: Float) {
        val ratio = (x / rowWidthPx.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
        val next = ceil(ratio * max).toInt().coerceIn(1, max)
        if (next != value) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onChange(next)
        }
    }

    Row(
        modifier = modifier
            .testTag("rating_input")
            .semantics {
                contentDescription = accessibilityLabel
                stateDescription = describe(value)
            }
            .onSizeChanged { rowWidthPx = it.width }
            .pointerInput(max, value) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    selectAtX(change.position.x)
                }
            },
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (i in 1..max) {
            val filled = i <= value
            val scale by animateFloatAsState(
                targetValue = if (filled && i == value) 1.15f else 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium,
                ),
                label = "star_scale_$i",
            )
            Box(
                modifier = Modifier
                    .testTag("rating_star_$i")
                    .minimumInteractiveComponentSize()
                    .size(48.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.RadioButton,
                        onClick = {
                            if (i != value) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onChange(i)
                            }
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (filled) Icons.Filled.Star else Icons.Outlined.StarOutline,
                    contentDescription = describe(i),
                    tint = tint,
                    modifier = Modifier
                        .size(starSize)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                        },
                )
            }
        }
    }
}
