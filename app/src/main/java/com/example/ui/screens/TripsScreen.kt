package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.data.AppState
import com.example.data.currentMonthIndex
import com.example.data.dayLabel
import com.example.data.formatClock
import com.example.data.formatEuro
import com.example.data.formatVatPercent
import com.example.data.isSameMonth
import com.example.data.placeById
import com.example.data.rideName
import com.example.data.stringsFor
import com.example.ui.components.FahrRow
import com.example.ui.components.toImageVector
import com.example.ui.theme.FahrRadius
import com.example.ui.theme.FahrSpace
import com.example.ui.theme.LocalFahrExtras

@Composable
fun TripsScreen(
    state: AppState,
    onOpenReceipt: (String) -> Unit,
    onBookRide: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val t = stringsFor(state.lang)
    val extras = LocalFahrExtras.current
    val now = System.currentTimeMillis()
    val trips = state.trips
    val monthTrips = trips.filter { isSameMonth(it.endedAt, now) }
    val spent = monthTrips.sumOf { it.cents }
    val monthName = t.months[currentMonthIndex(now)]

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            contentPadding = PaddingValues(top = FahrSpace.margin, bottom = FahrSpace.group),
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .windowInsetsPadding(WindowInsets.statusBars),
        ) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = FahrSpace.margin, vertical = FahrSpace.inline),
                ) {
                    Text(
                        text = t.tripsTitle,
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.semantics { heading() },
                    )
                    if (trips.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(FahrSpace.group))
                        Text(
                            text = formatEuro(spent),
                            style = MaterialTheme.typography.displayLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = t.tripsRidesIn(monthTrips.size, monthName),
                            style = MaterialTheme.typography.bodyLarge,
                            color = extras.mutedForeground,
                        )
                        Spacer(modifier = Modifier.height(FahrSpace.inset))
                    }
                }
            }

            if (trips.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = FahrSpace.margin, vertical = FahrSpace.group),
                    ) {
                        Text(
                            text = t.tripsEmpty,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Spacer(modifier = Modifier.height(FahrSpace.inset))
                        Button(
                            onClick = onBookRide,
                            shape = RoundedCornerShape(FahrRadius.control),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                            modifier = Modifier
                                .testTag("trips_book_button")
                                .fillMaxWidth()
                                .heightIn(min = 52.dp),
                        ) {
                            Text(
                                text = t.tripsBook,
                                style = MaterialTheme.typography.titleLarge,
                            )
                        }
                    }
                }
            } else {
                itemsIndexed(trips, key = { _, trip -> trip.id }) { index, trip ->
                    val place = placeById(trip.destId, state.savedPlaces)
                    val title = place?.name ?: trip.destName ?: t.tripsRideFallback
                    val icon = place?.icon?.toImageVector() ?: Icons.Outlined.LocationOn
                    FahrRow(
                        icon = icon,
                        title = title,
                        detail = "${dayLabel(trip.endedAt, state.lang, now)} ${formatClock(trip.endedAt)} · ${rideName(trip.kind)} · ${formatVatPercent(trip.vatRate)}",
                        value = formatEuro(trip.cents),
                        onClick = { onOpenReceipt(trip.id) },
                        accessibilityLabel = t.tripsReceiptFor(title, formatEuro(trip.cents)),
                        testTag = "trip_row_${trip.id}",
                        last = index == trips.lastIndex,
                    )
                }
            }
        }
    }
}
