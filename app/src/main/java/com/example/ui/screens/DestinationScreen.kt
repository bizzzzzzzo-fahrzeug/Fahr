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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.example.data.FeatureFlags
import com.example.data.Lang
import com.example.data.PLACES
import com.example.data.Place
import com.example.data.PlaceIcon
import com.example.data.formatEuro
import com.example.data.mapbox.MapboxConfig
import com.example.data.mapbox.StoredPlace
import com.example.data.quoteFor
import com.example.data.stringsFor
import com.example.data.toPlace
import com.example.ui.components.FahrRow
import com.example.ui.components.toImageVector
import com.example.ui.theme.FahrRadius
import com.example.ui.theme.FahrSpace
import com.example.ui.theme.LocalFahrExtras

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DestinationScreen(
    lang: Lang,
    pickup: Place,
    flags: FeatureFlags,
    savedPlaces: List<StoredPlace>,
    remoteResults: List<Place>,
    isSearching: Boolean,
    onQueryChange: (String) -> Unit,
    onClearSearch: () -> Unit,
    onSelectPlace: (Place) -> Unit,
    onBack: () -> Unit,
) {
    val t = stringsFor(lang)
    val extras = LocalFahrExtras.current
    val haptics = LocalHapticFeedback.current
    var query by rememberSaveable { mutableStateOf("") }

    DisposableEffect(Unit) {
        onDispose { onClearSearch() }
    }

    val savedAsPlaces = remember(savedPlaces) {
        val builtInIds = PLACES.map { it.id }.toSet()
        savedPlaces.map { it.toPlace() }.filterNot { it.id in builtInIds }.distinctBy { it.id }
    }

    val localAirports = remember { PLACES.filter { it.icon == PlaceIcon.FLIGHT } }
    val localStreetsAndHubs = remember { PLACES.filter { it.icon != PlaceIcon.FLIGHT } }

    val searchResults = remember(query, savedAsPlaces, remoteResults) {
        val trimmed = query.trim().lowercase()
        val combined = buildList {
            savedAsPlaces.filter { "${it.name} ${it.area}".lowercase().contains(trimmed) }.forEach(::add)
            PLACES.filter { "${it.name} ${it.area}".lowercase().contains(trimmed) }.forEach(::add)
            if (trimmed.length >= 2) {
                remoteResults.forEach(::add)
            }
        }
        val seenIds = mutableSetOf<String>()
        val seenLabels = mutableSetOf<String>()
        combined.filter { place ->
            val labelKey = "${place.name.lowercase()}|${place.area.lowercase()}"
            seenIds.add(place.id) && seenLabels.add(labelKey)
        }
    }

    val isQueryEmpty = query.trim().isEmpty()
    val savedHeader = if (lang == Lang.DE) "Gespeicherte Orte" else "Saved places"
    val airportsHeader = if (lang == Lang.DE) "Flughäfen in der Nähe" else "Nearby airports"
    val mgHeader = if (lang == Lang.DE) "Mönchengladbach · Straßen & Ziele" else "Mönchengladbach · Streets & places"

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = t.destTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("destination_back_button"),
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
        // Single inset source (Scaffold safeDrawing already accounts for keyboard IME and cutouts).
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.TopCenter,
        ) {
            LazyColumn(
                contentPadding = PaddingValues(bottom = FahrSpace.group),
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp),
            ) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                start = FahrSpace.margin,
                                end = FahrSpace.margin,
                                top = FahrSpace.item,
                                bottom = FahrSpace.stack,
                            ),
                    ) {
                        OutlinedTextField(
                            value = query,
                            onValueChange = {
                                query = it
                                onQueryChange(it)
                            },
                            placeholder = {
                                Text(
                                    text = t.destPlaceholder,
                                    color = extras.mutedForeground,
                                )
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(FahrRadius.control),
                            keyboardOptions = KeyboardOptions(
                                imeAction = ImeAction.Search,
                                autoCorrectEnabled = false,
                            ),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = extras.cardContainer,
                                unfocusedContainerColor = extras.cardContainer,
                                focusedTextColor = MaterialTheme.colorScheme.onBackground,
                                unfocusedTextColor = MaterialTheme.colorScheme.onBackground,
                                cursorColor = MaterialTheme.colorScheme.onBackground,
                                focusedBorderColor = MaterialTheme.colorScheme.onBackground,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                            ),
                            modifier = Modifier
                                .testTag("destination_search_input")
                                .fillMaxWidth()
                                .semantics { contentDescription = t.destSearchA11y },
                        )

                        if (MapboxConfig.isConfigured) {
                            Spacer(modifier = Modifier.height(FahrSpace.inline))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(FahrSpace.stack),
                            ) {
                                if (isSearching) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(14.dp),
                                        strokeWidth = 2.dp,
                                        color = extras.mutedForeground,
                                    )
                                }
                                Text(
                                    text = if (isSearching) t.destSearching else t.destMapboxHint,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = extras.mutedForeground,
                                )
                            }
                        }
                    }
                }

                if (isQueryEmpty) {
                    if (savedAsPlaces.isNotEmpty()) {
                        item(key = "header_saved") {
                            SectionLabel(text = savedHeader)
                        }
                        itemsIndexed(savedAsPlaces, key = { _, place -> "saved_${place.id}" }) { index, place ->
                            DestinationPlaceRow(
                                place = place,
                                pickup = pickup,
                                flags = flags,
                                testTag = "destination_saved_${place.id}",
                                last = index == savedAsPlaces.lastIndex,
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectPlace(place)
                                },
                            )
                        }
                    }

                    item(key = "header_airports") {
                        SectionLabel(text = airportsHeader)
                    }
                    itemsIndexed(localAirports, key = { _, place -> "airport_${place.id}" }) { index, place ->
                        DestinationPlaceRow(
                            place = place,
                            pickup = pickup,
                            flags = flags,
                            testTag = "destination_row_${place.id}",
                            last = index == localAirports.lastIndex,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectPlace(place)
                            },
                        )
                    }

                    item(key = "header_mg") {
                        SectionLabel(text = mgHeader)
                    }
                    itemsIndexed(localStreetsAndHubs, key = { _, place -> "mg_${place.id}" }) { index, place ->
                        DestinationPlaceRow(
                            place = place,
                            pickup = pickup,
                            flags = flags,
                            testTag = "destination_row_${place.id}",
                            last = index == localStreetsAndHubs.lastIndex,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectPlace(place)
                            },
                        )
                    }
                } else if (searchResults.isEmpty() && !isSearching) {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = FahrSpace.margin, vertical = FahrSpace.group),
                        ) {
                            Text(
                                text = t.destNothing(query.trim()),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                            Spacer(modifier = Modifier.height(FahrSpace.inline))
                            Text(
                                text = t.destHint,
                                style = MaterialTheme.typography.bodyMedium,
                                color = extras.mutedForeground,
                            )
                        }
                    }
                } else {
                    itemsIndexed(searchResults, key = { _, place -> place.id }) { index, place ->
                        DestinationPlaceRow(
                            place = place,
                            pickup = pickup,
                            flags = flags,
                            testTag = "destination_row_${place.id}",
                            last = index == searchResults.lastIndex,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectPlace(place)
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    val extras = LocalFahrExtras.current
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = extras.mutedForeground,
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = FahrSpace.margin,
                end = FahrSpace.margin,
                top = FahrSpace.item,
                bottom = FahrSpace.inline,
            )
            .semantics { heading() },
    )
}

@Composable
private fun DestinationPlaceRow(
    place: Place,
    pickup: Place,
    flags: FeatureFlags,
    testTag: String,
    last: Boolean,
    onClick: () -> Unit,
) {
    FahrRow(
        icon = place.icon.toImageVector(),
        title = place.name,
        detail = place.area,
        value = formatEuro(
            quoteFor(
                destId = place.id,
                kind = flags.defaultKind(),
                pickup = pickup,
                savedPlaces = listOf(place.toStored()),
                flags = flags,
            ).cents,
        ),
        onClick = onClick,
        testTag = testTag,
        last = last,
    )
}
