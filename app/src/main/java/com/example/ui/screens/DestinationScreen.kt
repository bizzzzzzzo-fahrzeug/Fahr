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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.example.data.FeatureFlags
import com.example.data.Lang
import com.example.data.PLACES
import com.example.data.Place
import com.example.data.formatEuro
import com.example.data.mapbox.MapboxConfig
import com.example.data.quoteFor
import com.example.data.stringsFor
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
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    DisposableEffect(Unit) {
        onDispose { onClearSearch() }
    }

    val localResults = remember(query) {
        val trimmed = query.trim().lowercase()
        if (trimmed.isEmpty()) {
            PLACES
        } else {
            PLACES.filter { "${it.name} ${it.area}".lowercase().contains(trimmed) }
        }
    }

    val results = remember(query, localResults, remoteResults) {
        val trimmed = query.trim()
        if (trimmed.length < 2 || remoteResults.isEmpty()) {
            localResults
        } else {
            val existingNames = localResults.map { it.name.lowercase() }.toSet()
            localResults + remoteResults.filterNot { it.name.lowercase() in existingNames }
        }
    }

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
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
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
                                focusedBorderColor = MaterialTheme.colorScheme.onBackground,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                            ),
                            modifier = Modifier
                                .testTag("destination_search_input")
                                .fillMaxWidth()
                                .focusRequester(focusRequester)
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

                if (results.isEmpty() && !isSearching) {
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
                    itemsIndexed(results, key = { _, place -> place.id }) { index, place ->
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
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectPlace(place)
                            },
                            testTag = "destination_row_${place.id}",
                            last = index == results.lastIndex,
                        )
                    }
                }
            }
        }
    }
}
