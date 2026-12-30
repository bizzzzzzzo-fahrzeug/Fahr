package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.data.AppState
import com.example.data.RideKind
import com.example.data.cloud.AppRole
import com.example.data.rideOptionsFor
import com.example.data.roleStringsFor
import com.example.data.stringsFor
import com.example.ui.components.ActiveCityTariffCard
import com.example.ui.components.FahrRow
import com.example.ui.theme.FahrRadius
import com.example.ui.theme.FahrSpace
import com.example.ui.theme.LocalFahrExtras

@Composable
fun ProfileScreen(
    role: AppRole,
    state: AppState,
    onToggleLang: () -> Unit,
    onSaveRiderAccount: (name: String, phone: String) -> Unit,
    onSaveDriverProfile: (
        name: String,
        phone: String,
        car: String,
        plate: String,
        kind: RideKind,
        homeBase: String,
        ordnungsnummer: String,
    ) -> Unit,
    onSwitchRole: (AppRole) -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val t = stringsFor(state.lang)
    val r = roleStringsFor(state.lang)
    val extras = LocalFahrExtras.current
    val profile = state.profile
    val isDriverMode = role == AppRole.DRIVER && profile?.driverApproved == true
    val enabledOptions = rideOptionsFor(state.flags)

    var nameInput by remember(profile?.fullName, state.userDisplayName) {
        mutableStateOf(profile?.fullName?.ifBlank { state.userDisplayName } ?: state.userDisplayName)
    }
    var phoneInput by remember(profile?.phone) { mutableStateOf(profile?.phone.orEmpty()) }
    var carInput by remember(profile?.car) { mutableStateOf(profile?.car.orEmpty()) }
    var plateInput by remember(profile?.plate) { mutableStateOf(profile?.plate.orEmpty()) }
    var ordnungsInput by remember(profile?.ordnungsnummer) { mutableStateOf(profile?.ordnungsnummer.orEmpty()) }
    var homeBaseInput by remember(profile?.homeBase) { mutableStateOf(profile?.homeBase.orEmpty()) }
    var selectedKind by remember(profile?.vehicleKind, state.flags) {
        val current = profile?.fleetKind() ?: state.flags.defaultKind()
        mutableStateOf(if (state.flags.isKindEnabled(current)) current else state.flags.defaultKind())
    }

    val docs = if (selectedKind != RideKind.TAXI) t.mietwagenDocuments else t.taxiDocuments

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
                top = FahrSpace.margin,
                bottom = FahrSpace.group,
            ),
            verticalArrangement = Arrangement.spacedBy(FahrSpace.item),
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .windowInsetsPadding(WindowInsets.statusBars)
                .imePadding(),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(FahrSpace.stack)) {
                    Text(
                        text = r.profileTitle,
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.semantics { heading() },
                    )
                    Surface(
                        shape = CircleShape,
                        color = if (isDriverMode) extras.signFill else extras.secondaryContainer,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = FahrSpace.item, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = if (isDriverMode) Icons.Outlined.VerifiedUser else Icons.Outlined.Person,
                                contentDescription = null,
                                tint = if (isDriverMode) extras.signInk else MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = if (isDriverMode) r.profileDriverBadge else r.profileRiderBadge,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (isDriverMode) extras.signInk else MaterialTheme.colorScheme.onBackground,
                            )
                        }
                    }
                    if (state.userEmail.isNotBlank()) {
                        Text(
                            text = state.userEmail,
                            style = MaterialTheme.typography.bodyMedium,
                            color = extras.mutedForeground,
                        )
                    }
                }
            }

            // Account / Vehicle Editor Card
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
                        Text(
                            text = if (isDriverMode) t.driveVehicleTitle else r.profileAccountSection,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        OutlinedTextField(
                            value = nameInput,
                            onValueChange = { nameInput = it },
                            label = { Text(t.driveNameLabel) },
                            singleLine = true,
                            modifier = Modifier
                                .testTag("profile_name_input")
                                .fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = phoneInput,
                            onValueChange = { phoneInput = it },
                            label = { Text(r.profilePhoneLabel) },
                            singleLine = true,
                            modifier = Modifier
                                .testTag("profile_phone_input")
                                .fillMaxWidth(),
                        )

                        if (isDriverMode) {
                            OutlinedTextField(
                                value = carInput,
                                onValueChange = { carInput = it },
                                label = { Text(t.driveCarLabel) },
                                singleLine = true,
                                modifier = Modifier
                                    .testTag("driver_car_input")
                                    .fillMaxWidth(),
                            )
                            OutlinedTextField(
                                value = plateInput,
                                onValueChange = { plateInput = it.uppercase() },
                                label = { Text(t.drivePlateLabel) },
                                singleLine = true,
                                modifier = Modifier
                                    .testTag("driver_plate_input")
                                    .fillMaxWidth(),
                            )
                            OutlinedTextField(
                                value = ordnungsInput,
                                onValueChange = { ordnungsInput = it },
                                label = { Text(r.verifyOrdnungLabel) },
                                singleLine = true,
                                modifier = Modifier
                                    .testTag("driver_ordnung_input")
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
                            if (selectedKind != RideKind.TAXI || state.flags.hasAnyMietwagenTier()) {
                                OutlinedTextField(
                                    value = homeBaseInput,
                                    onValueChange = { homeBaseInput = it },
                                    label = { Text(t.driveHomeBaseLabel) },
                                    supportingText = { Text(t.driveHomeBaseHint) },
                                    singleLine = true,
                                    modifier = Modifier
                                        .testTag("driver_home_base_input")
                                        .fillMaxWidth(),
                                )
                            }
                        }

                        Button(
                            onClick = {
                                if (isDriverMode) {
                                    onSaveDriverProfile(
                                        nameInput,
                                        phoneInput,
                                        carInput,
                                        plateInput,
                                        selectedKind,
                                        homeBaseInput,
                                        ordnungsInput,
                                    )
                                } else {
                                    onSaveRiderAccount(nameInput, phoneInput)
                                }
                            },
                            shape = RoundedCornerShape(FahrRadius.control),
                            modifier = Modifier
                                .testTag("save_profile_button")
                                .fillMaxWidth()
                                .heightIn(min = 48.dp),
                        ) {
                            Text(if (isDriverMode) t.driveSaveProfile else r.profileSaveAccount)
                        }
                    }
                }
            }

            // Mode Switcher & Language
            item {
                Card(
                    shape = RoundedCornerShape(FahrRadius.card),
                    colors = CardDefaults.cardColors(containerColor = extras.cardContainer),
                    border = extras.depthBorder,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column {
                        val targetRole = if (role == AppRole.RIDER) AppRole.DRIVER else AppRole.RIDER
                        val switchTitle = when {
                            role == AppRole.DRIVER -> r.profileSwitchToRider
                            profile?.driverApproved == true -> r.profileSwitchToDriver
                            else -> r.profileCheckDriverStatus
                        }
                        val switchDetail = if (role == AppRole.DRIVER) r.profileSwitchToRiderHint else r.profileSwitchToDriverHint

                        Row(
                            modifier = Modifier
                                .testTag("profile_switch_role_row")
                                .fillMaxWidth()
                                .heightIn(min = 60.dp)
                                .clickable { onSwitchRole(targetRole) }
                                .padding(horizontal = FahrSpace.inset, vertical = FahrSpace.item),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(FahrSpace.item),
                        ) {
                            Icon(
                                imageVector = if (role == AppRole.DRIVER) Icons.Outlined.Person else Icons.Outlined.DirectionsCar,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onBackground,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = switchTitle,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onBackground,
                                )
                                Text(
                                    text = switchDetail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = extras.mutedForeground,
                                )
                            }
                            Icon(
                                imageVector = Icons.Outlined.SwapHoriz,
                                contentDescription = null,
                                tint = extras.mutedForeground,
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(
                            modifier = Modifier
                                .testTag("profile_language_row")
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .clickable(onClick = onToggleLang)
                                .padding(horizontal = FahrSpace.inset, vertical = FahrSpace.item),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(FahrSpace.item),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Public,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onBackground,
                            )
                            Text(
                                text = r.profileLanguageLabel,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = t.otherLangName,
                                style = MaterialTheme.typography.bodyMedium,
                                color = extras.mutedForeground,
                            )
                        }
                    }
                }
            }

            if (isDriverMode) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(FahrSpace.inline)) {
                        Text(
                            text = t.drivePapers,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        docs.forEachIndexed { index, doc ->
                            FahrRow(
                                icon = Icons.Filled.CheckCircle,
                                title = doc.title,
                                detail = doc.detail,
                                last = index == docs.lastIndex,
                            )
                        }
                    }
                }
            }

            // Read-only fleet module flags summary
            item {
                Card(
                    shape = RoundedCornerShape(FahrRadius.card),
                    colors = CardDefaults.cardColors(containerColor = extras.cardContainer),
                    border = extras.depthBorder,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(FahrSpace.inset),
                        verticalArrangement = Arrangement.spacedBy(FahrSpace.stack),
                    ) {
                        Text(
                            text = t.accountModulesTitle,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        ActiveCityTariffCard(flags = state.flags, lang = state.lang)
                        val rows = listOf(
                            t.moduleTaxi to state.flags.taxiEnabled,
                            t.moduleAirportFlat to state.flags.airportFlatRatesEnabled,
                            t.moduleMietwagen to state.flags.mietwagenEnabled,
                            t.moduleGreen to state.flags.greenEnabled,
                            t.moduleXl to state.flags.xlEnabled,
                            t.moduleRueckkehr to state.flags.rueckkehrpflichtEnabled,
                            t.moduleMindestentgelt to state.flags.mindestentgeltEnabled,
                        )
                        rows.forEach { (label, enabled) ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.weight(1f),
                                )
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (enabled) extras.signFill else extras.secondaryContainer,
                                ) {
                                    Text(
                                        text = if (enabled) t.moduleOn else t.moduleOff,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (enabled) extras.signInk else extras.mutedForeground,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                OutlinedButton(
                    onClick = onSignOut,
                    shape = RoundedCornerShape(FahrRadius.control),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                    modifier = Modifier
                        .testTag("profile_sign_out_button")
                        .fillMaxWidth()
                        .heightIn(min = 52.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.Logout,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.size(FahrSpace.stack))
                    Text(t.accountSignOut)
                }
                Spacer(modifier = Modifier.height(FahrSpace.stack))
            }
        }
    }
}
