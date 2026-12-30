package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.FeatureFlags
import com.example.data.Lang
import com.example.data.cityTariffFor
import com.example.ui.theme.FahrRadius
import com.example.ui.theme.FahrSpace
import com.example.ui.theme.LocalFahrExtras

/**
 * Compact summary card displaying the active admin-configured city Taxiordnung
 * (base + per-km day/night rate and airport flat-rate posture).
 */
@Composable
fun ActiveCityTariffCard(
    flags: FeatureFlags,
    lang: Lang,
    modifier: Modifier = Modifier,
) {
    val extras = LocalFahrExtras.current
    val tariff = cityTariffFor(flags.cityId)
    val hasFlatsForCity = tariff.airportFlatRates.isNotEmpty()
    val flatsActive = flags.airportFlatRatesEnabled && hasFlatsForCity

    val headerLabel = if (lang == Lang.DE) "Aktiver Stadttarif" else "Active city tariff"
    val airportText = when {
        flatsActive -> if (lang == Lang.DE) {
            "Flughafen-Festpreise aktiv (${tariff.airportCodesLabel()})"
        } else {
            "Airport flat rates active (${tariff.airportCodesLabel()})"
        }
        hasFlatsForCity && !flags.airportFlatRatesEnabled -> if (lang == Lang.DE) {
            "Flughafenfahrten nach Taxameter (Festpreise aus)"
        } else {
            "Airport rides metered (flat rates off)"
        }
        else -> if (lang == Lang.DE) {
            "Flughafenfahrten nach Taxameter"
        } else {
            "Airport rides metered"
        }
    }
    val tieredNote = if (tariff.hasTieredNote) {
        if (lang == Lang.DE) {
            "Schätzwert auf Basis der Anfangsstufe · MwSt.: 7 % ≤ 50 km, 19 % > 50 km."
        } else {
            "Estimated from base distance band · VAT: 7 % ≤ 50 km, 19 % > 50 km."
        }
    } else {
        if (lang == Lang.DE) {
            "MwSt.: 7 % ≤ 50 km, 19 % > 50 km · Wartezeit nach Taxameter."
        } else {
            "VAT: 7 % ≤ 50 km, 19 % > 50 km · Waiting time per taximeter."
        }
    }

    Card(
        shape = RoundedCornerShape(FahrRadius.control),
        colors = CardDefaults.cardColors(containerColor = extras.secondaryContainer),
        modifier = modifier
            .testTag("active_city_tariff_card")
            .fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = FahrSpace.item, vertical = FahrSpace.stack),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "$headerLabel · ${tariff.displayName}",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (flatsActive) extras.signFill else extras.cardContainer,
                ) {
                    Text(
                        text = tariff.effectiveDate(lang),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = if (flatsActive) extras.signInk else extras.mutedForeground,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
            Text(
                text = tariff.summaryLine(lang),
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = airportText,
                style = MaterialTheme.typography.bodySmall,
                color = extras.mutedForeground,
            )
            Text(
                text = tieredNote,
                style = MaterialTheme.typography.labelSmall,
                color = extras.mutedForeground,
            )
        }
    }
}
