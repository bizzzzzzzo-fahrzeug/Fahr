package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.data.AppState
import com.example.data.FahrRepository
import com.example.data.Lang
import com.example.data.LocalPreferences
import com.example.data.cloud.AppRole
import com.example.data.cloud.FahrCloudRepository
import com.example.data.currentPickup
import com.example.data.roleStringsFor
import com.example.data.stringsFor
import com.example.ui.FahrEvent
import com.example.ui.FahrViewModel
import com.example.ui.auth.signOutWithCleanup
import com.example.ui.components.AccountModulesSheet
import com.example.ui.components.DriverLocationBroadcaster
import com.example.ui.components.RideChatSheet
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.DestinationScreen
import com.example.ui.screens.DriverDispatchScreen
import com.example.ui.screens.DriverEarningsScreen
import com.example.ui.screens.DriverVerificationScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.ReceiptScreen
import com.example.ui.screens.RideScreen
import com.example.ui.screens.TripsScreen
import com.example.ui.theme.FahrTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable

// Rider navigation destinations
@Serializable data object RideRoute
@Serializable data object TripsRoute
@Serializable data object RiderProfileRoute
@Serializable data object DestinationRoute
@Serializable data class ReceiptRoute(val id: String)

// Driver navigation destinations
@Serializable data object DriverDispatchRoute
@Serializable data object DriverEarningsRoute
@Serializable data object DriverProfileRoute

private data class TabItem(
    val route: Any,
    val label: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector,
    val testTag: String,
)

private fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { auth ->
        trySend(auth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            FahrTheme {
                AppContent()
            }
        }
    }
}

@Composable
private fun AppContent() {
    val context = LocalContext.current
    val appContext = remember(context) { context.applicationContext }
    val scope = rememberCoroutineScope()
    val prefsRepo = remember(appContext) { FahrRepository(appContext) }
    val prefs by remember(prefsRepo) { prefsRepo.prefsFlow }
        .collectAsStateWithLifecycle(initialValue = LocalPreferences())
    var chosenAuthRole by remember { mutableStateOf<AppRole?>(null) }
    val effectiveRole = chosenAuthRole ?: prefs.selectedRole
    val auth by produceState<FirebaseAuth?>(initialValue = null) {
        value = withContext(Dispatchers.IO) { Firebase.auth }
    }
    val activeAuth = auth
    if (activeAuth == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
        )
        return
    }

    val authFlow = remember(activeAuth) { activeAuth.authStateFlow() }
    val initialUser = remember(activeAuth) { activeAuth.currentUser }
    val currentUser by authFlow.collectAsStateWithLifecycle(initialValue = initialUser)

    val user = currentUser
    if (user == null) {
        AuthScreen(
            lang = prefs.lang,
            selectedRole = effectiveRole,
            onSelectRole = { role ->
                chosenAuthRole = role
                scope.launch { prefsRepo.saveSelectedRole(role) }
            },
            onToggleLang = {
                scope.launch {
                    prefsRepo.saveLanguage(if (prefs.lang == Lang.DE) Lang.EN else Lang.DE)
                }
            },
            onAuthSuccess = {
                // AuthStateListener updates currentUser reactively; effectiveRole is locked in memory.
            },
        )
    } else {
        // Key composition and ViewModel by UID so sign-out/account switch cleanly tears down listeners.
        key(user.uid) {
            val db by produceState<FirebaseFirestore?>(initialValue = null, user.uid) {
                val databaseId = appContext.getString(R.string.firestore_database_id)
                value = withContext(Dispatchers.IO) { FirebaseFirestore.getInstance(databaseId) }
            }
            val activeDb = db
            if (activeDb == null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background),
                )
            } else {
                val viewModel: FahrViewModel = viewModel(
                    key = user.uid,
                    factory = viewModelFactory {
                        initializer {
                            val app = checkNotNull(this[APPLICATION_KEY]) {
                                "APPLICATION_KEY missing from CreationExtras"
                            }
                            FahrViewModel(
                                cloudRepo = FahrCloudRepository(activeDb, activeAuth),
                                prefsRepo = FahrRepository(app.applicationContext),
                                currentUserId = user.uid,
                                userEmail = user.email.orEmpty(),
                                userDisplayName = user.displayName.orEmpty(),
                                initialRole = effectiveRole,
                            )
                        }
                    },
                )
                LaunchedEffect(user.uid, viewModel) {
                    viewModel.ensureCloudStreamsActive()
                    if (viewModel.state.value.selectedRole != effectiveRole) {
                        viewModel.setSelectedRole(effectiveRole)
                    }
                }
                FahrApp(
                    viewModel = viewModel,
                    onRoleChanged = { role -> chosenAuthRole = role },
                    onSignedOut = {
                        viewModel.stopCloudStreams()
                        chosenAuthRole = AppRole.RIDER
                        viewModel.setSelectedRole(AppRole.RIDER)
                        scope.launch { prefsRepo.saveSelectedRole(AppRole.RIDER) }
                    },
                )
            }
        }
    }
}

@Composable
private fun FahrApp(
    viewModel: FahrViewModel,
    onRoleChanged: (AppRole) -> Unit,
    onSignedOut: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val isRouteLoading by viewModel.isRouteLoading.collectAsStateWithLifecycle()
    val remoteSearchResults by viewModel.remoteSearchResults.collectAsStateWithLifecycle()
    val isSearching by viewModel.isSearching.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val t = stringsFor(state.lang)
    var showAccountSheet by remember { mutableStateOf(false) }
    var chatCounterpartyName by remember { mutableStateOf("") }
    var chatRole by remember { mutableStateOf(AppRole.RIDER) }
    var pendingReceiptId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is FahrEvent.OpenReceipt -> {
                    pendingReceiptId = event.tripId
                }
                is FahrEvent.ShowMessage -> {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    val result = snackbarHostState.showSnackbar(
                        message = event.message,
                        actionLabel = event.actionLabel,
                        duration = SnackbarDuration.Short,
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        event.onAction?.invoke()
                    }
                }
            }
        }
    }

    val doSignOut: () -> Unit = {
        showAccountSheet = false
        viewModel.closeChat()
        onSignedOut()
        signOutWithCleanup(credentialManager = CredentialManager.create(context), scope = scope)
    }

    if (showAccountSheet) {
        AccountModulesSheet(
            userName = state.profile?.fullName?.ifBlank { state.userDisplayName } ?: state.userDisplayName,
            userEmail = state.userEmail,
            flags = state.flags,
            lang = state.lang,
            t = t,
            onToggleLang = viewModel::toggleLang,
            onSignOut = doSignOut,
            onDismiss = { showAccountSheet = false },
        )
    }

    if (state.chatRideId != null) {
        RideChatSheet(
            lang = state.lang,
            counterpartyName = chatCounterpartyName,
            myRole = chatRole,
            currentUserId = viewModel.currentUserId,
            messages = state.chatMessages,
            onSendMessage = { text -> viewModel.sendChatMessage(text, chatRole) },
            onDismiss = viewModel::closeChat,
        )
    }

    when {
        state.selectedRole == AppRole.DRIVER && state.isLoadingCloud -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
        }

        state.selectedRole == AppRole.DRIVER && state.profile?.driverApproved != true -> {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
            ) { innerPadding ->
                DriverVerificationScreen(
                    state = state,
                    onToggleLang = viewModel::toggleLang,
                    onSwitchToRider = {
                        onRoleChanged(AppRole.RIDER)
                        viewModel.setSelectedRole(AppRole.RIDER)
                    },
                    onSignOut = doSignOut,
                    onSubmitVerification = viewModel::submitDriverVerification,
                    modifier = Modifier.padding(innerPadding),
                )
            }
        }

        state.selectedRole == AppRole.DRIVER -> {
            DriverShell(
                state = state,
                viewModel = viewModel,
                snackbarHostState = snackbarHostState,
                onOpenChat = { rideId, riderName ->
                    chatRole = AppRole.DRIVER
                    chatCounterpartyName = riderName
                    viewModel.openChat(rideId)
                },
                onSwitchToRider = {
                    onRoleChanged(AppRole.RIDER)
                    viewModel.setSelectedRole(AppRole.RIDER)
                },
                onSignOut = doSignOut,
            )
        }

        else -> {
            RiderShell(
                state = state,
                viewModel = viewModel,
                snackbarHostState = snackbarHostState,
                isRouteLoading = isRouteLoading,
                remoteSearchResults = remoteSearchResults,
                isSearching = isSearching,
                pendingReceiptId = pendingReceiptId,
                onConsumePendingReceipt = { pendingReceiptId = null },
                onOpenAccountSheet = { showAccountSheet = true },
                onOpenChat = { rideId, driverName ->
                    chatRole = AppRole.RIDER
                    chatCounterpartyName = driverName
                    viewModel.openChat(rideId)
                },
                onSwitchToDriver = {
                    onRoleChanged(AppRole.DRIVER)
                    viewModel.setSelectedRole(AppRole.DRIVER)
                },
                onSignOut = doSignOut,
            )
        }
    }
}

@Composable
private fun RiderShell(
    state: AppState,
    viewModel: FahrViewModel,
    snackbarHostState: SnackbarHostState,
    isRouteLoading: Boolean,
    remoteSearchResults: List<com.example.data.Place>,
    isSearching: Boolean,
    pendingReceiptId: String?,
    onConsumePendingReceipt: () -> Unit,
    onOpenAccountSheet: () -> Unit,
    onOpenChat: (rideId: String, driverName: String) -> Unit,
    onSwitchToDriver: () -> Unit,
    onSignOut: () -> Unit,
) {
    val t = stringsFor(state.lang)
    val r = roleStringsFor(state.lang)
    val navController = rememberNavController()

    LaunchedEffect(pendingReceiptId) {
        if (pendingReceiptId != null) {
            navController.navigate(ReceiptRoute(pendingReceiptId))
            onConsumePendingReceipt()
        }
    }

    val tabs = remember(t, r) {
        listOf(
            TabItem(
                route = RideRoute,
                label = t.tabRide,
                icon = Icons.Outlined.DirectionsCar,
                selectedIcon = Icons.Filled.DirectionsCar,
                testTag = "tab_ride",
            ),
            TabItem(
                route = TripsRoute,
                label = t.tabTrips,
                icon = Icons.Outlined.Schedule,
                selectedIcon = Icons.Filled.Schedule,
                testTag = "tab_trips",
            ),
            TabItem(
                route = RiderProfileRoute,
                label = r.tabProfile,
                icon = Icons.Outlined.Person,
                selectedIcon = Icons.Filled.Person,
                testTag = "tab_rider_profile",
            ),
        )
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDest = navBackStackEntry?.destination
    val showTabs = currentDest == null ||
        currentDest.hasRoute<RideRoute>() ||
        currentDest.hasRoute<TripsRoute>() ||
        currentDest.hasRoute<RiderProfileRoute>()

    fun navigateToTab(route: Any) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    AdaptiveShellLayout(
        tabs = tabs,
        showTabs = showTabs,
        snackbarHostState = snackbarHostState,
        isSelected = { route ->
            when (route) {
                is RideRoute -> currentDest?.hasRoute<RideRoute>() == true
                is TripsRoute -> currentDest?.hasRoute<TripsRoute>() == true
                is RiderProfileRoute -> currentDest?.hasRoute<RiderProfileRoute>() == true
                else -> false
            }
        },
        onSelectTab = ::navigateToTab,
    ) { contentModifier ->
        NavHost(
            navController = navController,
            startDestination = RideRoute,
            modifier = contentModifier,
        ) {
            composable<RideRoute> {
                RideScreen(
                    state = state,
                    mapboxClient = viewModel.mapboxClient,
                    isRouteLoading = isRouteLoading,
                    onToggleLang = viewModel::toggleLang,
                    onOpenAccount = onOpenAccountSheet,
                    onRetrySync = viewModel::retrySync,
                    onOpenDestination = { navController.navigate(DestinationRoute) },
                    onSelectDest = viewModel::setDest,
                    onSelectKind = viewModel::setKind,
                    onRequestRide = viewModel::requestRide,
                    onCancelRide = viewModel::cancelRide,
                    onMessageDriver = onOpenChat,
                    onLocationResolved = viewModel::updatePickupFromLocation,
                    onLocationDenied = viewModel::notifyLocationDenied,
                )
            }
            composable<TripsRoute> {
                TripsScreen(
                    state = state,
                    onOpenReceipt = { id -> navController.navigate(ReceiptRoute(id)) },
                    onBookRide = { navigateToTab(RideRoute) },
                )
            }
            composable<RiderProfileRoute> {
                ProfileScreen(
                    role = AppRole.RIDER,
                    state = state,
                    onToggleLang = viewModel::toggleLang,
                    onSaveRiderAccount = viewModel::saveRiderAccount,
                    onSaveDriverProfile = viewModel::saveDriverProfile,
                    onSwitchRole = { target ->
                        if (target == AppRole.DRIVER) onSwitchToDriver()
                    },
                    onSignOut = onSignOut,
                )
            }
            composable<DestinationRoute> {
                DestinationScreen(
                    lang = state.lang,
                    pickup = state.currentPickup(),
                    flags = state.flags,
                    savedPlaces = state.savedPlaces,
                    remoteResults = remoteSearchResults,
                    isSearching = isSearching,
                    onQueryChange = viewModel::searchDestinations,
                    onClearSearch = viewModel::clearRemoteSearch,
                    onSelectPlace = { place ->
                        viewModel.selectPlace(place)
                        navController.popBackStack()
                    },
                    onBack = { navController.popBackStack() },
                )
            }
            composable<ReceiptRoute> { entry ->
                val route = entry.toRoute<ReceiptRoute>()
                ReceiptScreen(
                    tripId = route.id,
                    state = state,
                    onRateTrip = viewModel::rateTrip,
                    onBack = { navController.popBackStack() },
                )
            }
        }
    }
}

@Composable
private fun DriverShell(
    state: AppState,
    viewModel: FahrViewModel,
    snackbarHostState: SnackbarHostState,
    onOpenChat: (rideId: String, riderName: String) -> Unit,
    onSwitchToRider: () -> Unit,
    onSignOut: () -> Unit,
) {
    val r = roleStringsFor(state.lang)
    val navController = rememberNavController()
    val shouldBroadcastLocation = state.online || state.activeDriverRide != null

    DriverLocationBroadcaster(
        active = shouldBroadcastLocation,
        onLocationUpdate = viewModel::publishDriverLocation,
    )

    val tabs = remember(r) {
        listOf(
            TabItem(
                route = DriverDispatchRoute,
                label = r.tabDispatch,
                icon = Icons.Outlined.Map,
                selectedIcon = Icons.Filled.Map,
                testTag = "tab_driver_map",
            ),
            TabItem(
                route = DriverEarningsRoute,
                label = r.tabEarnings,
                icon = Icons.Outlined.AccountBalanceWallet,
                selectedIcon = Icons.Filled.AccountBalanceWallet,
                testTag = "tab_driver_earnings",
            ),
            TabItem(
                route = DriverProfileRoute,
                label = r.tabProfile,
                icon = Icons.Outlined.Person,
                selectedIcon = Icons.Filled.Person,
                testTag = "tab_driver_profile",
            ),
        )
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDest = navBackStackEntry?.destination

    fun navigateToTab(route: Any) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    AdaptiveShellLayout(
        tabs = tabs,
        showTabs = true,
        snackbarHostState = snackbarHostState,
        isSelected = { route ->
            when (route) {
                is DriverDispatchRoute -> currentDest?.hasRoute<DriverDispatchRoute>() == true
                is DriverEarningsRoute -> currentDest?.hasRoute<DriverEarningsRoute>() == true
                is DriverProfileRoute -> currentDest?.hasRoute<DriverProfileRoute>() == true
                else -> false
            }
        },
        onSelectTab = ::navigateToTab,
    ) { contentModifier ->
        NavHost(
            navController = navController,
            startDestination = DriverDispatchRoute,
            modifier = contentModifier,
        ) {
            composable<DriverDispatchRoute> {
                DriverDispatchScreen(
                    state = state,
                    mapboxClient = viewModel.mapboxClient,
                    onSetOnline = viewModel::setOnline,
                    onSelectRequest = viewModel::selectOpenRequest,
                    onToggleShowAllRegions = viewModel::toggleShowAllRegions,
                    onAcceptRequest = { rideId -> viewModel.acceptRequest(rideId) },
                    onDeclineRequest = { rideId -> viewModel.declineRequest(rideId) },
                    onMarkPickedUp = viewModel::markDriverPickedUp,
                    onCompleteRide = viewModel::completeActiveDriverRide,
                    onMessageRider = onOpenChat,
                    onConfirmReturnedToBase = viewModel::confirmReturnedToBase,
                )
            }
            composable<DriverEarningsRoute> {
                DriverEarningsScreen(state = state)
            }
            composable<DriverProfileRoute> {
                ProfileScreen(
                    role = AppRole.DRIVER,
                    state = state,
                    onToggleLang = viewModel::toggleLang,
                    onSaveRiderAccount = viewModel::saveRiderAccount,
                    onSaveDriverProfile = viewModel::saveDriverProfile,
                    onSwitchRole = { target ->
                        if (target == AppRole.RIDER) onSwitchToRider()
                    },
                    onSignOut = onSignOut,
                )
            }
        }
    }
}

@Composable
private fun AdaptiveShellLayout(
    tabs: List<TabItem>,
    showTabs: Boolean,
    snackbarHostState: SnackbarHostState,
    isSelected: (Any) -> Boolean,
    onSelectTab: (Any) -> Unit,
    content: @Composable (Modifier) -> Unit,
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 840.dp && showTabs

        Row(modifier = Modifier.fillMaxSize()) {
            if (useRail) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ) {
                    tabs.forEach { tab ->
                        val selected = isSelected(tab.route)
                        NavigationRailItem(
                            selected = selected,
                            onClick = { onSelectTab(tab.route) },
                            icon = {
                                Icon(
                                    imageVector = if (selected) tab.selectedIcon else tab.icon,
                                    contentDescription = tab.label,
                                )
                            },
                            label = { Text(tab.label) },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.secondary,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                            modifier = Modifier.testTag(tab.testTag),
                        )
                    }
                }
            }

            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                bottomBar = {
                    if (showTabs && !useRail) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            windowInsets = WindowInsets.navigationBars,
                        ) {
                            tabs.forEach { tab ->
                                val selected = isSelected(tab.route)
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { onSelectTab(tab.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.icon,
                                            contentDescription = tab.label,
                                        )
                                    },
                                    label = { Text(tab.label) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.secondary,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    ),
                                    modifier = Modifier.testTag(tab.testTag),
                                )
                            }
                        }
                    }
                },
            ) { innerPadding ->
                val contentModifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .let { m ->
                        if (useRail) m.windowInsetsPadding(WindowInsets.navigationBars) else m
                    }
                content(contentModifier)
            }
        }
    }
}
