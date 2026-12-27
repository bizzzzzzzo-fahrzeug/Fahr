package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AppState
import com.example.data.PICKUP
import com.example.data.dayLabel
import com.example.data.formatClock
import com.example.data.formatEuro
import com.example.data.formatKm
import com.example.data.placeById
import com.example.data.rideName
import com.example.data.stringsFor
import com.example.data.vatSplit
import com.example.ui.components.LicensePlate
import com.example.ui.components.RatingInput
import com.example.ui.components.RoofSign
import com.example.ui.theme.FahrRadius
import com.example.ui.theme.FahrSpace
import com.example.ui.theme.LocalFahrExtras

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReceiptScreen(
    tripId: String,
    state: AppState,
    onRateTrip: (String, Int) -> Unit,
    onBack: () -> Unit,
) {
    val t = stringsFor(state.lang)
    val extras = LocalFahrExtras.current
    val trip = state.trips.find { it.id == tripId }
    val destName = placeById(trip?.destId, state.savedPlaces)?.name ?: trip?.destName

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = t.receiptTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("receipt_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = t.back,
                            tint = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { innerPadding ->
        if (trip == null || destName == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = FahrSpace.margin)
                    .background(MaterialTheme.colorScheme.background),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = t.receiptGone,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center,
                )
            }
            return@Scaffold
        }

        val split = vatSplit(trip.cents, trip.vatRate)
        val now = System.currentTimeMillis()
        val firstName = trip.driver.name.substringBefore(" ")

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(
                        horizontal = FahrSpace.margin,
                        vertical = FahrSpace.margin,
                    ),
            ) {
                RoofSign(size = 28.sp)
                Spacer(modifier = Modifier.height(FahrSpace.inset))
                Text(
                    text = t.receiptArrivedAt(destName),
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = t.receiptWhen(
                        dayLabel(trip.endedAt, state.lang, now),
                        formatClock(trip.endedAt),
                        trip.pickupName ?: PICKUP.name,
                    ),
                    style = MaterialTheme.typography.bodyLarge,
                    color = extras.mutedForeground,
                )

                Spacer(modifier = Modifier.height(FahrSpace.group))

                ReceiptLine(
                    label = "${rideName(trip.kind)} · ${t.receiptTariffLabel(trip.tariffMode, trip.nightTariff)}",
                    value = "${formatKm(trip.km)}, ${trip.min} min",
                )
                ReceiptLine(
                    label = "Netto",
                    value = formatEuro(split.net),
                )
                ReceiptLine(
                    label = t.receiptVatLabel(split.rate),
                    value = formatEuro(split.vat),
                )
                ReceiptLine(
                    label = t.receiptTotal,
                    value = formatEuro(trip.cents),
                    strong = true,
                )

                Spacer(modifier = Modifier.height(FahrSpace.group))

                LicensePlate(value = trip.driver.plate, size = 28.sp)
                Spacer(modifier = Modifier.height(FahrSpace.stack))
                Text(
                    text = "${trip.driver.name}, ${trip.driver.car}",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )

                Spacer(modifier = Modifier.height(FahrSpace.group))

                Text(
                    text = if (trip.rating > 0) t.receiptYourRating else t.receiptHowWas(firstName),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(modifier = Modifier.height(FahrSpace.stack))
                RatingInput(
                    value = trip.rating,
                    onChange = { value ->
                        if (trip.rating == 0) {
                            onRateTrip(trip.id, value)
                        }
                    },
                    accessibilityLabel = t.receiptRateA11y,
                    describe = { value -> t.receiptStars(value, 5) },
                    tint = MaterialTheme.colorScheme.onBackground,
                )

                Spacer(modifier = Modifier.height(FahrSpace.pause))

                Button(
                    onClick = onBack,
                    shape = RoundedCornerShape(FahrRadius.control),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    modifier = Modifier
                        .testTag("receipt_done_button")
                        .fillMaxWidth()
                        .heightIn(min = 56.dp),
                ) {
                    Text(
                        text = t.receiptDone,
                        style = MaterialTheme.typography.titleLarge,
                    )
                }

                Spacer(modifier = Modifier.height(FahrSpace.group))
            }
        }
    }
}

@Composable
private fun ReceiptLine(
    label: String,
    value: String,
    strong: Boolean = false,
) {
    val extras = LocalFahrExtras.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .padding(vertical = FahrSpace.item),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = if (strong) FontWeight.SemiBold else FontWeight.Normal,
                ),
                color = if (strong) MaterialTheme.colorScheme.onBackground else extras.mutedForeground,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = value,
                style = if (strong) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }
        HorizontalDivider(
            thickness = 0.5.dp,
            color = MaterialTheme.colorScheme.outlineVariant,
        )
    }
}
