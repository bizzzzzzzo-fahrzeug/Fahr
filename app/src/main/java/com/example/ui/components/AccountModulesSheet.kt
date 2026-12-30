package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.FahrStrings
import com.example.data.FeatureFlags
import com.example.data.Lang
import com.example.ui.theme.FahrRadius
import com.example.ui.theme.FahrSpace
import com.example.ui.theme.LocalFahrExtras

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountModulesSheet(
    userName: String,
    userEmail: String,
    flags: FeatureFlags,
    lang: Lang,
    t: FahrStrings,
    onToggleLang: () -> Unit,
    onSignOut: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val extras = LocalFahrExtras.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = extras.cardContainer,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = FahrSpace.margin, vertical = FahrSpace.item),
            verticalArrangement = Arrangement.spacedBy(FahrSpace.item),
        ) {
            Text(
                text = t.accountTitle,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground,
            )

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = userName.ifBlank { "Fahr User" },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                if (userEmail.isNotBlank()) {
                    Text(
                        text = userEmail,
                        style = MaterialTheme.typography.bodyMedium,
                        color = extras.mutedForeground,
                    )
                }
            }

            OutlinedButton(
                onClick = onToggleLang,
                shape = RoundedCornerShape(FahrRadius.control),
                modifier = Modifier
                    .testTag("sheet_language_toggle")
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Public,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(modifier = Modifier.padding(4.dp))
                Text(
                    text = t.otherLangName,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Text(
                text = t.accountModulesTitle,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )

            ActiveCityTariffCard(flags = flags, lang = lang)

            ModuleStatusRow(label = t.moduleTaxi, enabled = flags.taxiEnabled, t = t)
            ModuleStatusRow(label = t.moduleMietwagen, enabled = flags.mietwagenEnabled, t = t)
            ModuleStatusRow(label = t.moduleGreen, enabled = flags.greenEnabled, t = t)
            ModuleStatusRow(label = t.moduleXl, enabled = flags.xlEnabled, t = t)
            ModuleStatusRow(label = t.moduleRueckkehr, enabled = flags.rueckkehrpflichtEnabled, t = t)
            ModuleStatusRow(label = t.moduleMindestentgelt, enabled = flags.mindestentgeltEnabled, t = t)
            ModuleStatusRow(label = t.moduleAirportFlat, enabled = flags.airportFlatRatesEnabled, t = t)

            Text(
                text = t.accountModulesNote,
                style = MaterialTheme.typography.bodySmall,
                color = extras.mutedForeground,
            )

            Spacer(modifier = Modifier.height(FahrSpace.stack))

            Button(
                onClick = onSignOut,
                shape = RoundedCornerShape(FahrRadius.control),
                colors = ButtonDefaults.buttonColors(
                    containerColor = extras.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.error,
                ),
                modifier = Modifier
                    .testTag("sign_out_button")
                    .fillMaxWidth()
                    .heightIn(min = 52.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.Logout,
                    contentDescription = null,
                )
                Spacer(modifier = Modifier.padding(4.dp))
                Text(
                    text = t.accountSignOut,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                )
            }

            Spacer(modifier = Modifier.height(FahrSpace.group))
        }
    }
}

@Composable
private fun ModuleStatusRow(
    label: String,
    enabled: Boolean,
    t: FahrStrings,
) {
    val extras = LocalFahrExtras.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 40.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.weight(1f),
        )
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = if (enabled) extras.signFill else extras.secondaryContainer,
        ) {
            Text(
                text = if (enabled) t.moduleOn else t.moduleOff,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = if (enabled) extras.signInk else extras.mutedForeground,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
    }
}
