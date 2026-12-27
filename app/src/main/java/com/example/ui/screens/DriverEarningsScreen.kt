package com.example.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.data.AppState
import com.example.data.RideKind
import com.example.data.formatClock
import com.example.data.formatEuro
import com.example.data.formatVatPercent
import com.example.data.isTodayOrAfterStartOfDay
import com.example.data.roleStringsFor
import com.example.data.stringsFor
import com.example.ui.components.FahrRow
import com.example.ui.theme.FahrRadius
import com.example.ui.theme.FahrSpace
import com.example.ui.theme.LocalFahrExtras

@Composable
fun DriverEarningsScreen(
    state: AppState,
    modifier: Modifier = Modifier,
) {
    val t = stringsFor(state.lang)
    val r = roleStringsFor(state.lang)
    val extras = LocalFahrExtras.current
    val now = System.currentTimeMillis()
    val allJobs = state.jobs
    val todayJobs = allJobs.filter { isTodayOrAfterStartOfDay(it.at, now) }
    val totalEarned = allJobs.sumOf { it.cents }
    val todayEarned = todayJobs.sumOf { it.cents }
    val isMietwagen = state.profile?.fleetKind()?.let { it != RideKind.TAXI } == true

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
                        .padding(horizontal = FahrSpace.margin),
                    verticalArrangement = Arrangement.spacedBy(FahrSpace.item),
                ) {
                    Text(
                        text = r.earningsTitle,
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.semantics { heading() },
                    )

                    Card(
                        shape = RoundedCornerShape(FahrRadius.card),
                        colors = CardDefaults.cardColors(containerColor = extras.signFill),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(FahrSpace.inset),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = r.earningsTotalLabel,
                                style = MaterialTheme.typography.labelLarge,
                                color = extras.signInk,
                            )
                            Text(
                                text = formatEuro(totalEarned),
                                style = MaterialTheme.typography.displayLarge,
                                color = extras.signInk,
                            )
                            Text(
                                text = r.earningsTripsCount(allJobs.size),
                                style = MaterialTheme.typography.bodyMedium,
                                color = extras.signInk.copy(alpha = 0.85f),
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(FahrSpace.item),
                    ) {
                        Card(
                            shape = RoundedCornerShape(FahrRadius.card),
                            colors = CardDefaults.cardColors(containerColor = extras.cardContainer),
                            border = extras.depthBorder,
                            modifier = Modifier.weight(1f),
                        ) {
                            Column(
                                modifier = Modifier.padding(FahrSpace.inset),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = r.earningsTodayLabel,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = extras.mutedForeground,
                                )
                                Text(
                                    text = formatEuro(todayEarned),
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = MaterialTheme.colorScheme.onBackground,
                                )
                                Text(
                                    text = if (isMietwagen) t.driveEarnedTodayMietwagen else t.driveEarnedTodayTaxi,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = extras.mutedForeground,
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(FahrSpace.stack))
                    Text(
                        text = r.earningsAllTrips,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )

                    if (allJobs.isEmpty()) {
                        Text(
                            text = r.earningsEmpty,
                            style = MaterialTheme.typography.bodyMedium,
                            color = extras.mutedForeground,
                            modifier = Modifier.padding(vertical = FahrSpace.stack),
                        )
                    }
                }
            }

            itemsIndexed(allJobs, key = { _, job -> job.id }) { index, job ->
                FahrRow(
                    icon = Icons.Filled.DirectionsCar,
                    title = job.to,
                    detail = "${formatClock(job.at)} · ${job.from} · ${formatVatPercent(job.vatRate)} MwSt.",
                    value = formatEuro(job.cents),
                    testTag = "earnings_job_${job.id}",
                    last = index == allJobs.lastIndex,
                )
            }
        }
    }
}
