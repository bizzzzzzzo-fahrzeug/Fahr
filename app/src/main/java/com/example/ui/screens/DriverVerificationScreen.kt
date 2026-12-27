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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.HourglassTop
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.data.AppState
import com.example.data.RideKind
import com.example.data.cloud.DriverApprovalStatus
import com.example.data.rideOptionsFor
import com.example.data.roleStringsFor
import com.example.data.stringsFor
import com.example.ui.theme.FahrRadius
import com.example.ui.theme.FahrSpace
import com.example.ui.theme.LocalFahrExtras

@Composable
fun DriverVerificationScreen(
    state: AppState,
    onToggleLang: () -> Unit,
    onSwitchToRider: () -> Unit,
    onSignOut: () -> Unit,
    onSubmitVerification: (
        fullName: String,
        phone: String,
        car: String,
        plate: String,
        vehicleKind: RideKind,
        homeBase: String,
        pScheinNumber: String,
        pScheinExpiry: String,
        concessionNumber: String,
        ordnungsnummer: String,
    ) -> Unit,
    modifier: Modifier = Modifier,
) {
    val t = stringsFor(state.lang)
    val r = roleStringsFor(state.lang)
    val extras = LocalFahrExtras.current
    val profile = state.profile
    val status = profile?.approvalStatusEnum() ?: DriverApprovalStatus.NONE
    val enabledOptions = rideOptionsFor(state.flags)

    var nameInput by remember(profile?.fullName, state.userDisplayName) {
        mutableStateOf(profile?.fullName?.ifBlank { state.userDisplayName } ?: state.userDisplayName)
    }
    var phoneInput by remember(profile?.phone) { mutableStateOf(profile?.phone.orEmpty()) }
    var carInput by remember(profile?.car) { mutableStateOf(profile?.car.orEmpty()) }
    var plateInput by remember(profile?.plate) { mutableStateOf(profile?.plate.orEmpty()) }
    var selectedKind by remember(profile?.vehicleKind, state.flags) {
        val current = profile?.fleetKind() ?: state.flags.defaultKind()
        mutableStateOf(if (state.flags.isKindEnabled(current)) current else state.flags.defaultKind())
    }
    var homeBaseInput by remember(profile?.homeBase) { mutableStateOf(profile?.homeBase.orEmpty()) }
    var pScheinInput by remember(profile?.pScheinNumber) { mutableStateOf(profile?.pScheinNumber.orEmpty()) }
    var pScheinExpiryInput by remember(profile?.pScheinExpiry) { mutableStateOf(profile?.pScheinExpiry.orEmpty()) }
    var concessionInput by remember(profile?.concessionNumber) { mutableStateOf(profile?.concessionNumber.orEmpty()) }
    var ordnungsInput by remember(profile?.ordnungsnummer) { mutableStateOf(profile?.ordnungsnummer.orEmpty()) }

    val statusText = when (status) {
        DriverApprovalStatus.PENDING -> r.verifyStatusPending
        DriverApprovalStatus.REJECTED -> r.verifyStatusRejected
        DriverApprovalStatus.APPROVED -> r.verifyStatusApproved
        DriverApprovalStatus.NONE -> r.verifyStatusNone
    }
    val statusIcon = when (status) {
        DriverApprovalStatus.PENDING -> Icons.Outlined.HourglassTop
        DriverApprovalStatus.REJECTED -> Icons.Outlined.WarningAmber
        else -> Icons.Outlined.Shield
    }
    val statusColor = when (status) {
        DriverApprovalStatus.PENDING -> extras.signFill
        DriverApprovalStatus.REJECTED -> MaterialTheme.colorScheme.errorContainer
        else -> extras.secondaryContainer
    }
    val statusInk = when (status) {
        DriverApprovalStatus.PENDING -> extras.signInk
        DriverApprovalStatus.REJECTED -> MaterialTheme.colorScheme.onErrorContainer
        else -> MaterialTheme.colorScheme.onBackground
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            contentPadding = PaddingValues(
                start = FahrSpace.margin,
                end = FahrSpace.margin,
                top = FahrSpace.item,
                bottom = FahrSpace.group,
            ),
            verticalArrangement = Arrangement.spacedBy(FahrSpace.item),
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .imePadding(),
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = r.verifyTitle,
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.semantics { heading() },
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onToggleLang,
                            modifier = Modifier
                                .testTag("verify_lang_button")
                                .semantics { contentDescription = t.otherLangA11y },
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Public,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onBackground,
                            )
                        }
                        IconButton(
                            onClick = onSignOut,
                            modifier = Modifier
                                .testTag("verify_sign_out_button")
                                .semantics { contentDescription = t.accountSignOut },
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.Logout,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onBackground,
                            )
                        }
                    }
                }
            }

            item {
                Text(
                    text = r.verifySubtitle,
                    style = MaterialTheme.typography.bodyLarge,
                    color = extras.mutedForeground,
                )
            }

            item {
                Card(
                    shape = RoundedCornerShape(FahrRadius.card),
                    colors = CardDefaults.cardColors(containerColor = statusColor),
                    modifier = Modifier
                        .testTag("verification_status_card")
                        .fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(FahrSpace.inset),
                        verticalArrangement = Arrangement.spacedBy(FahrSpace.stack),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(FahrSpace.stack),
                        ) {
                            Icon(
                                imageVector = statusIcon,
                                contentDescription = null,
                                tint = statusInk,
                                modifier = Modifier.size(22.dp),
                            )
                            Text(
                                text = statusText,
                                style = MaterialTheme.typography.titleMedium,
                                color = statusInk,
                            )
                        }
                        if (status == DriverApprovalStatus.PENDING) {
                            Text(
                                text = r.verifyPendingBanner,
                                style = MaterialTheme.typography.bodyMedium,
                                color = statusInk,
                            )
                        } else if (status == DriverApprovalStatus.REJECTED) {
                            Text(
                                text = r.verifyRejectedBanner,
                                style = MaterialTheme.typography.bodyMedium,
                                color = statusInk,
                            )
                        }
                        if (!profile?.approvalNote.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(FahrRadius.control),
                                color = MaterialTheme.colorScheme.background.copy(alpha = 0.6f),
                            ) {
                                Text(
                                    text = "${r.verifyAdminNoteLabel}: ${profile?.approvalNote}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.padding(FahrSpace.stack),
                                )
                            }
                        }
                    }
                }
            }

            item {
                Card(
                    shape = RoundedCornerShape(FahrRadius.card),
                    colors = CardDefaults.cardColors(containerColor = extras.cardContainer),
                    border = extras.depthBorder,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(FahrSpace.inset),
                        verticalArrangement = Arrangement.spacedBy(FahrSpace.item),
                    ) {
                        OutlinedTextField(
                            value = nameInput,
                            onValueChange = { nameInput = it },
                            label = { Text(t.driveNameLabel) },
                            singleLine = true,
                            modifier = Modifier
                                .testTag("verify_name_input")
                                .fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = phoneInput,
                            onValueChange = { phoneInput = it },
                            label = { Text(r.verifyPhoneLabel) },
                            singleLine = true,
                            modifier = Modifier
                                .testTag("verify_phone_input")
                                .fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = carInput,
                            onValueChange = { carInput = it },
                            label = { Text(t.driveCarLabel) },
                            singleLine = true,
                            modifier = Modifier
                                .testTag("verify_car_input")
                                .fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = plateInput,
                            onValueChange = { plateInput = it.uppercase() },
                            label = { Text(t.drivePlateLabel) },
                            singleLine = true,
                            modifier = Modifier
                                .testTag("verify_plate_input")
                                .fillMaxWidth(),
                        )
                        if (enabledOptions.size > 1) {
                            Text(
                                text = t.driveFleetLabel,
                                style = MaterialTheme.typography.labelLarge,
                                color = extras.mutedForeground,
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(FahrSpace.stack)) {
                                items(enabledOptions, key = { it.kind }) { option ->
                                    FilterChip(
                                        selected = selectedKind == option.kind,
                                        onClick = { selectedKind = option.kind },
                                        label = { Text(option.name) },
                                        modifier = Modifier.heightIn(min = 48.dp),
                                    )
                                }
                            }
                        }
                        OutlinedTextField(
                            value = pScheinInput,
                            onValueChange = { pScheinInput = it },
                            label = { Text(r.verifyPScheinLabel) },
                            singleLine = true,
                            modifier = Modifier
                                .testTag("verify_pschein_input")
                                .fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = pScheinExpiryInput,
                            onValueChange = { pScheinExpiryInput = it },
                            label = { Text(r.verifyPScheinExpiryLabel) },
                            singleLine = true,
                            modifier = Modifier
                                .testTag("verify_pschein_expiry_input")
                                .fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = concessionInput,
                            onValueChange = { concessionInput = it },
                            label = { Text(r.verifyConcessionLabel) },
                            singleLine = true,
                            modifier = Modifier
                                .testTag("verify_concession_input")
                                .fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = ordnungsInput,
                            onValueChange = { ordnungsInput = it },
                            label = { Text(r.verifyOrdnungLabel) },
                            singleLine = true,
                            modifier = Modifier
                                .testTag("verify_ordnung_input")
                                .fillMaxWidth(),
                        )
                        if (selectedKind != RideKind.TAXI || state.flags.hasAnyMietwagenTier()) {
                            OutlinedTextField(
                                value = homeBaseInput,
                                onValueChange = { homeBaseInput = it },
                                label = { Text(t.driveHomeBaseLabel) },
                                supportingText = { Text(t.driveHomeBaseHint) },
                                singleLine = true,
                                modifier = Modifier
                                    .testTag("verify_home_base_input")
                                    .fillMaxWidth(),
                            )
                        }

                        Button(
                            onClick = {
                                onSubmitVerification(
                                    nameInput,
                                    phoneInput,
                                    carInput,
                                    plateInput,
                                    selectedKind,
                                    homeBaseInput,
                                    pScheinInput,
                                    pScheinExpiryInput,
                                    concessionInput,
                                    ordnungsInput,
                                )
                            },
                            shape = RoundedCornerShape(FahrRadius.control),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                            modifier = Modifier
                                .testTag("verify_submit_button")
                                .fillMaxWidth()
                                .heightIn(min = 52.dp),
                        ) {
                            Text(
                                text = if (status == DriverApprovalStatus.PENDING) r.verifyUpdateSubmission else r.verifySubmit,
                                style = MaterialTheme.typography.titleLarge,
                            )
                        }
                    }
                }
            }

            item {
                OutlinedButton(
                    onClick = onSwitchToRider,
                    shape = RoundedCornerShape(FahrRadius.control),
                    modifier = Modifier
                        .testTag("verify_switch_to_rider_button")
                        .fillMaxWidth()
                        .heightIn(min = 52.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Person,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.size(FahrSpace.stack))
                    Text(r.verifySwitchToRider)
                }
            }

            item {
                Surface(
                    shape = CircleShape,
                    color = extras.secondaryContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = r.verifyAdminHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = extras.mutedForeground,
                        modifier = Modifier.padding(horizontal = FahrSpace.inset, vertical = FahrSpace.stack),
                    )
                }
                Spacer(modifier = Modifier.height(FahrSpace.stack))
            }
        }
    }
}
