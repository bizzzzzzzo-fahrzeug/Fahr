package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ActiveRide
import com.example.data.AppState
import com.example.data.DISPATCH_RADIUS_KM
import com.example.data.Driver
import com.example.data.DriverJob
import com.example.data.FahrRepository
import com.example.data.Lang
import com.example.data.LocalPreferences
import com.example.data.PICKUP_WAIT_MIN
import com.example.data.PLACES
import com.example.data.Place
import com.example.data.PlaceIcon
import com.example.data.RideKind
import com.example.data.RidePhase
import com.example.data.TariffMode
import com.example.data.cloud.AppRole
import com.example.data.cloud.FahrCloudRepository
import com.example.data.cloud.RideRecord
import com.example.data.cloud.RideStatus
import com.example.data.cloud.UserProfile
import com.example.data.currentPickup
import com.example.data.driverPayoutCents
import com.example.data.mapbox.GeoPoint
import com.example.data.mapbox.MapboxClient
import com.example.data.mapbox.MapboxConfig
import com.example.data.placeById
import com.example.data.quoteFor
import com.example.data.roleStringsFor
import com.example.data.straightKm
import com.example.data.stringsFor
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface FahrEvent {
    data class OpenReceipt(val tripId: String) : FahrEvent
    data class ShowMessage(
        val message: String,
        val actionLabel: String? = null,
        val onAction: (() -> Unit)? = null,
    ) : FahrEvent
}

class FahrViewModel(
    private val cloudRepo: FahrCloudRepository,
    private val prefsRepo: FahrRepository,
    val currentUserId: String,
    private val userEmail: String,
    private val userDisplayName: String,
    initialRole: AppRole = AppRole.RIDER,
) : ViewModel() {
    val mapboxClient = MapboxClient()

    private val _state = MutableStateFlow(
        AppState(
            selectedRole = initialRole,
            userEmail = userEmail,
            userDisplayName = userDisplayName,
        ),
    )
    val state: StateFlow<AppState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<FahrEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<FahrEvent> = _events.asSharedFlow()

    private val _isRouteLoading = MutableStateFlow(false)
    val isRouteLoading: StateFlow<Boolean> = _isRouteLoading.asStateFlow()

    private val _remoteSearchResults = MutableStateFlow<List<Place>>(emptyList())
    val remoteSearchResults: StateFlow<List<Place>> = _remoteSearchResults.asStateFlow()

    private val _isSearching = MutableStateFlow(false)
    val isSearching: StateFlow<Boolean> = _isSearching.asStateFlow()

    private var routeFetchJob: Job? = null
    private var approachRouteFetchJob: Job? = null
    private var searchJob: Job? = null
    private var openRequestsJob: Job? = null
    private var chatJob: Job? = null
    private var cloudStreamJobs: List<Job> = emptyList()
    private var isCloudActive = false
    private var lastActiveRiderRideId: String? = null
    private var lastApproachFetchRideId: String? = null
    private var lastApproachFetchPoint: GeoPoint? = null
    private var lastApproachFetchAtMs: Long = 0L
    private var lastDriverPublishAtMs: Long = 0L
    private var lastDriverPublishPoint: GeoPoint? = null
    private var cachedOpenRequests: List<RideRecord> = emptyList()
    private var cachedRiderRides: List<RideRecord> = emptyList()
    private var cachedDriverRides: List<RideRecord> = emptyList()

    init {
        viewModelScope.launch {
            val prefs = prefsRepo.loadPreferences()
            _state.update { s ->
                s.copy(
                    lang = prefs.lang,
                    savedPlaces = prefs.savedPlaces,
                    pickupOverride = prefs.pickupOverride,
                )
            }
        }
        viewModelScope.launch {
            cloudRepo.ensureProfileExists(displayName = userDisplayName, email = userEmail)
        }
        observeCloudStreams()
    }

    private fun unwrapFirestoreError(error: Throwable, context: String): String? {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        if (!cloudRepo.isCurrentUser(currentUserId)) return null
        val rootError = firestoreError ?: error
        Log.w(TAG, "Error observing $context", rootError)
        return rootError.localizedMessage ?: "Failed to sync $context"
    }

    fun stopCloudStreams() {
        isCloudActive = false
        cloudStreamJobs.forEach { it.cancel() }
        cloudStreamJobs = emptyList()
        openRequestsJob?.cancel()
        openRequestsJob = null
        approachRouteFetchJob?.cancel()
        approachRouteFetchJob = null
        chatJob?.cancel()
        chatJob = null
        _state.update { it.copy(cloudError = null) }
    }

    fun ensureCloudStreamsActive() {
        if (!isCloudActive || cloudStreamJobs.none { it.isActive }) {
            _state.update { it.copy(cloudError = null, isLoadingCloud = true) }
            viewModelScope.launch {
                cloudRepo.ensureProfileExists(displayName = userDisplayName, email = userEmail)
            }
            observeCloudStreams()
        } else if (_state.value.cloudError != null) {
            _state.update { it.copy(cloudError = null) }
        }
    }

    private fun observeCloudStreams() {
        cloudStreamJobs.forEach { it.cancel() }
        isCloudActive = true

        val flagsJob = viewModelScope.launch {
            cloudRepo.observeFeatureFlags(currentUserId)
                .catch { err ->
                    unwrapFirestoreError(err, "feature flags")?.let { msg ->
                        _state.update { it.copy(cloudError = msg) }
                    }
                }
                .collect { flags ->
                    _state.update { s ->
                        val nextKind = if (flags.isKindEnabled(s.kind)) s.kind else flags.defaultKind()
                        s.copy(flags = flags, kind = nextKind, cloudError = null)
                    }
                    recomputeDriverView()
                }
        }

        val profileJob = viewModelScope.launch {
            cloudRepo.observeUserProfile(currentUserId)
                .catch { err ->
                    unwrapFirestoreError(err, "user profile")?.let { msg ->
                        _state.update { it.copy(cloudError = msg, isLoadingCloud = false) }
                    }
                }
                .collect { profile ->
                    _state.update { s ->
                        s.copy(
                            profile = profile,
                            online = profile?.driverApproved == true && profile.online,
                            isLoadingCloud = false,
                        )
                    }
                    syncOpenRequestsListener(profile)
                    recomputeDriverView()
                }
        }

        val riderRidesJob = viewModelScope.launch {
            cloudRepo.observeRiderRides(currentUserId)
                .catch { err ->
                    unwrapFirestoreError(err, "rider rides")?.let { msg ->
                        _state.update { it.copy(cloudError = msg) }
                    }
                }
                .collect { rides ->
                    val previousActiveId = lastActiveRiderRideId
                    cachedRiderRides = rides
                    val active = rides.firstOrNull {
                        it.statusEnum() == RideStatus.REQUESTED ||
                            it.statusEnum() == RideStatus.ACCEPTED ||
                            it.statusEnum() == RideStatus.ONBOARD
                    }
                    lastActiveRiderRideId = active?.id
                    val completedTrips = rides
                        .filter { it.statusEnum() == RideStatus.COMPLETED }
                        .map { it.toTrip() }

                    _state.update { s ->
                        s.copy(
                            ride = active?.toActiveRide(),
                            trips = completedTrips,
                        )
                    }

                    if (previousActiveId != null && active == null) {
                        val justFinished = rides.firstOrNull {
                            it.id == previousActiveId && it.statusEnum() == RideStatus.COMPLETED
                        }
                        if (justFinished != null) {
                            _events.tryEmit(FahrEvent.OpenReceipt(justFinished.id))
                        }
                    }

                    val targetDest = active?.destId ?: _state.value.destId
                    if (active != null && !targetDest.isNullOrBlank() && _state.value.activeRoute?.destId != targetDest) {
                        refreshRouteFor(targetDest)
                    }
                    refreshApproachRouteIfNeeded(active)
                }
        }

        val driverRidesJob = viewModelScope.launch {
            cloudRepo.observeDriverRides(currentUserId)
                .catch { err ->
                    unwrapFirestoreError(err, "driver rides")?.let { msg ->
                        _state.update { it.copy(cloudError = msg) }
                    }
                }
                .collect { rides ->
                    cachedDriverRides = rides
                    recomputeDriverView()
                }
        }

        cloudStreamJobs = listOf(flagsJob, profileJob, riderRidesJob, driverRidesJob)
    }

    /** Only admin-approved online drivers subscribe to open ride requests. */
    private fun syncOpenRequestsListener(profile: UserProfile?) {
        val shouldListen = profile?.driverApproved == true &&
            profile.online &&
            profile.hasVehicleDetails()
        if (!shouldListen) {
            openRequestsJob?.cancel()
            openRequestsJob = null
            cachedOpenRequests = emptyList()
            _state.update {
                it.copy(
                    openRequests = emptyList(),
                    selectedRequestId = null,
                    request = null,
                )
            }
            return
        }
        if (openRequestsJob?.isActive == true) return
        openRequestsJob = viewModelScope.launch {
            cloudRepo.observeOpenRequests(currentUserId)
                .catch { err ->
                    unwrapFirestoreError(err, "open requests")?.let { msg ->
                        _state.update { it.copy(cloudError = msg) }
                    }
                }
                .collect { open ->
                    cachedOpenRequests = open
                    recomputeDriverView()
                }
        }
    }

    private fun recomputeDriverView() {
        val snapshot = _state.value
        val profile = snapshot.profile
        val driverLat = profile?.driverLat ?: snapshot.currentPickup().lat
        val driverLng = profile?.driverLng ?: snapshot.currentPickup().lng
        val driverKind = profile?.fleetKind() ?: RideKind.TAXI

        val activeAssigned = cachedDriverRides.firstOrNull {
            it.statusEnum() == RideStatus.ACCEPTED || it.statusEnum() == RideStatus.ONBOARD
        }
        val activeJob = activeAssigned?.toDriverJob()
        val activePhase = when (activeAssigned?.statusEnum()) {
            RideStatus.ONBOARD -> RidePhase.ONBOARD
            else -> RidePhase.ARRIVING
        }

        val completedJobs = cachedDriverRides
            .filter { it.statusEnum() == RideStatus.COMPLETED }
            .map { it.toDriverJob() }

        val eligibleOpen = if (profile?.driverApproved == true && profile.online && activeAssigned == null) {
            cachedOpenRequests.filter { req ->
                req.riderId != currentUserId &&
                    currentUserId !in req.declinedBy &&
                    req.kindEnum() == driverKind
            }
        } else {
            emptyList()
        }

        val nearbyOpen = eligibleOpen.filter { req ->
            straightKm(driverLat, driverLng, req.pickupLat, req.pickupLng) <= DISPATCH_RADIUS_KM
        }
        val outOfRangeCount = (eligibleOpen.size - nearbyOpen.size).coerceAtLeast(0)
        val matchingOpen = (if (snapshot.showAllRegions) eligibleOpen else nearbyOpen)
            .sortedBy { req -> straightKm(driverLat, driverLng, req.pickupLat, req.pickupLng) }
            .map { it.toDriverJob() }

        val chosenId = when {
            matchingOpen.any { it.id == snapshot.selectedRequestId } -> snapshot.selectedRequestId
            else -> matchingOpen.firstOrNull()?.id
        }
        val chosenJob = matchingOpen.firstOrNull { it.id == chosenId }

        _state.update { s ->
            s.copy(
                activeDriverRide = activeJob,
                activeDriverRidePhase = activePhase,
                openRequests = matchingOpen,
                outOfRangeRequestCount = outOfRangeCount,
                selectedRequestId = chosenId,
                request = chosenJob,
                jobs = completedJobs,
            )
        }
    }

    private fun RideRecord.toActiveRide() = ActiveRide(
        id = id,
        phase = when (statusEnum()) {
            RideStatus.REQUESTED -> RidePhase.SEARCHING
            RideStatus.ACCEPTED -> RidePhase.ARRIVING
            RideStatus.ONBOARD -> RidePhase.ONBOARD
            else -> RidePhase.SEARCHING
        },
        destId = destId,
        destName = destName,
        destArea = destArea,
        destLat = destLat,
        destLng = destLng,
        kind = kindEnum(),
        tariffMode = tariffModeEnum(),
        nightTariff = nightTariff,
        vatRate = vatRate,
        km = km,
        min = minutes.toInt(),
        cents = cents.toInt(),
        driver = if (!driverId.isNullOrBlank()) {
            Driver(
                name = driverName.orEmpty().ifBlank { "Fahrer" },
                rating = driverRating.orEmpty().ifBlank { "4,95" },
                car = driverCar.orEmpty().ifBlank { "Taxi" },
                plate = driverPlate.orEmpty().ifBlank { "MG TX" },
            )
        } else {
            null
        },
        driverLat = driverLat,
        driverLng = driverLng,
        pickupMin = PICKUP_WAIT_MIN,
        pickupLat = pickupLat,
        pickupLng = pickupLng,
        pickupName = pickupName,
    )

    private fun RideRecord.toDriverJob(): DriverJob {
        val kindValue = kindEnum()
        val gross = cents.toInt()
        val payout = driverPayoutCents(gross, kindValue)
        val ts = (completedAt ?: acceptedAt ?: createdAt)?.toDate()?.time ?: System.currentTimeMillis()
        return DriverJob(
            id = id,
            from = pickupName,
            to = destName,
            destId = destId,
            destArea = destArea,
            km = km,
            min = minutes.toInt(),
            cents = payout,
            kind = kindValue,
            tariffMode = TariffMode.fromWire(tariffMode),
            nightTariff = nightTariff,
            vatRate = vatRate,
            at = ts,
            riderName = riderName,
            pickupLat = pickupLat,
            pickupLng = pickupLng,
            destLat = destLat,
            destLng = destLng,
        )
    }

    private fun persistLocalPrefs() {
        val s = _state.value
        viewModelScope.launch {
            prefsRepo.updatePreferences {
                LocalPreferences(
                    lang = s.lang,
                    selectedRole = s.selectedRole,
                    savedPlaces = s.savedPlaces,
                    pickupOverride = s.pickupOverride,
                )
            }
        }
    }

    fun retrySync() {
        _state.update { it.copy(cloudError = null) }
        observeCloudStreams()
    }

    fun toggleLang() {
        _state.update { s -> s.copy(lang = if (s.lang == Lang.DE) Lang.EN else Lang.DE) }
        persistLocalPrefs()
    }

    fun setSelectedRole(role: AppRole) {
        _state.update { s -> s.copy(selectedRole = role) }
        persistLocalPrefs()
    }

    fun toggleShowAllRegions() {
        _state.update { s -> s.copy(showAllRegions = !s.showAllRegions) }
        recomputeDriverView()
    }

    fun selectOpenRequest(rideId: String?) {
        _state.update { s ->
            val job = s.openRequests.firstOrNull { it.id == rideId }
            s.copy(
                selectedRequestId = job?.id,
                request = job,
            )
        }
    }

    fun setDest(destId: String?) {
        _state.update { s ->
            s.copy(
                destId = destId,
                activeRoute = if (s.activeRoute?.destId == destId) s.activeRoute else null,
            )
        }
        refreshRouteFor(destId)
    }

    fun selectPlace(place: Place) {
        val isBuiltIn = PLACES.any { it.id == place.id }
        _state.update { s ->
            val updatedSaved = if (isBuiltIn) {
                s.savedPlaces
            } else {
                (listOf(place.toStored()) + s.savedPlaces.filterNot { it.id == place.id }).take(40)
            }
            s.copy(
                destId = place.id,
                savedPlaces = updatedSaved,
                activeRoute = if (s.activeRoute?.destId == place.id) s.activeRoute else null,
            )
        }
        persistLocalPrefs()
        refreshRouteFor(place.id)
    }

    fun setKind(kind: RideKind) {
        if (!_state.value.flags.isKindEnabled(kind)) return
        _state.update { s -> s.copy(kind = kind) }
    }

    private fun refreshRouteFor(destId: String?) {
        routeFetchJob?.cancel()
        if (destId == null || !MapboxConfig.isConfigured) {
            _isRouteLoading.value = false
            return
        }
        val snapshot = _state.value
        val dest = placeById(destId, snapshot.savedPlaces) ?: return
        val pickup = snapshot.currentPickup()

        _isRouteLoading.value = true
        routeFetchJob = viewModelScope.launch {
            val route = mapboxClient.fetchDirections(
                destId = dest.id,
                origin = GeoPoint(pickup.lat, pickup.lng),
                destination = GeoPoint(dest.lat, dest.lng),
            )
            _isRouteLoading.value = false
            if (route != null) {
                _state.update { s ->
                    val currentDest = s.ride?.destId ?: s.destId
                    if (currentDest == dest.id) s.copy(activeRoute = route) else s
                }
            }
        }
    }

    private fun refreshApproachRouteIfNeeded(active: RideRecord?) {
        if (active == null || active.statusEnum() != RideStatus.ACCEPTED ||
            active.driverLat == null || active.driverLng == null
        ) {
            approachRouteFetchJob?.cancel()
            approachRouteFetchJob = null
            lastApproachFetchRideId = null
            lastApproachFetchPoint = null
            lastApproachFetchAtMs = 0L
            if (_state.value.approachRoute != null) {
                _state.update { it.copy(approachRoute = null) }
            }
            return
        }

        val approachId = "approach_${active.id}"
        val driverPt = GeoPoint(active.driverLat, active.driverLng)
        val pickupPt = GeoPoint(active.pickupLat, active.pickupLng)
        val now = System.currentTimeMillis()
        val sameRide = lastApproachFetchRideId == active.id
        val movedKm = lastApproachFetchPoint?.let {
            straightKm(it.lat, it.lng, driverPt.lat, driverPt.lng)
        } ?: Double.MAX_VALUE
        val elapsedMs = now - lastApproachFetchAtMs

        if (!MapboxConfig.isConfigured) {
            return
        }
        val shouldFetch = !sameRide ||
            _state.value.approachRoute?.destId != approachId ||
            (movedKm >= 0.12 && elapsedMs >= 7_000L) ||
            (movedKm >= 0.03 && elapsedMs >= 20_000L)
        if (!shouldFetch) return

        lastApproachFetchRideId = active.id
        lastApproachFetchPoint = driverPt
        lastApproachFetchAtMs = now
        approachRouteFetchJob?.cancel()
        approachRouteFetchJob = viewModelScope.launch {
            val route = mapboxClient.fetchDirections(
                destId = approachId,
                origin = driverPt,
                destination = pickupPt,
            )
            if (route != null) {
                _state.update { s ->
                    if (s.ride?.id == active.id && s.ride.phase == RidePhase.ARRIVING) {
                        s.copy(approachRoute = route)
                    } else {
                        s
                    }
                }
            }
        }
    }

    /**
     * Streams live driver GPS coordinates to Firestore for both dispatch matching and
     * real-time taxi-to-pickup tracking on the rider map. Throttled to protect quota.
     */
    fun publishDriverLocation(lat: Double, lng: Double) {
        val s = _state.value
        val profile = s.profile ?: return
        if (!profile.driverApproved) return
        val activeJob = s.activeDriverRide
        if (!s.online && activeJob == null) return

        val now = System.currentTimeMillis()
        val movedKm = lastDriverPublishPoint?.let {
            straightKm(it.lat, it.lng, lat, lng)
        } ?: Double.MAX_VALUE
        val elapsedMs = now - lastDriverPublishAtMs
        val shouldSend = lastDriverPublishPoint == null ||
            (movedKm >= 0.01 && elapsedMs >= 3_500L) ||
            (movedKm >= 0.03 && elapsedMs >= 1_500L)
        if (!shouldSend) return

        lastDriverPublishAtMs = now
        lastDriverPublishPoint = GeoPoint(lat, lng)
        _state.update { current ->
            current.copy(
                profile = current.profile?.copy(driverLat = lat, driverLng = lng),
            )
        }
        viewModelScope.launch {
            if (activeJob != null) {
                cloudRepo.updateDriverLocationOnRide(activeJob.id, lat, lng)
            }
            if (s.online) {
                cloudRepo.updateDriverPresence(online = true, lat = lat, lng = lng)
            }
        }
    }

    fun searchDestinations(query: String) {
        searchJob?.cancel()
        val trimmed = query.trim()
        if (!MapboxConfig.isConfigured || trimmed.length < 2) {
            _remoteSearchResults.value = emptyList()
            _isSearching.value = false
            return
        }
        _isSearching.value = true
        searchJob = viewModelScope.launch {
            delay(280L)
            val snapshot = _state.value
            val pickup = snapshot.currentPickup()
            val results = mapboxClient.searchPlaces(
                query = trimmed,
                proximity = GeoPoint(pickup.lat, pickup.lng),
                lang = snapshot.lang,
            )
            _remoteSearchResults.value = results
            _isSearching.value = false
        }
    }

    fun clearRemoteSearch() {
        searchJob?.cancel()
        _remoteSearchResults.value = emptyList()
        _isSearching.value = false
    }

    fun updatePickupFromLocation(lat: Double, lng: Double) {
        val label = stringsFor(_state.value.lang).myLocationLabel
        val newPickup = Place(
            id = "gps_pickup",
            name = label,
            area = "${String.format(java.util.Locale.US, "%.4f", lat)}, ${String.format(java.util.Locale.US, "%.4f", lng)}",
            lat = lat,
            lng = lng,
            icon = PlaceIcon.PIN,
        )
        _state.update { s ->
            s.copy(
                pickupOverride = newPickup.toStored(),
                activeRoute = null,
            )
        }
        persistLocalPrefs()
        val activeDest = _state.value.ride?.destId ?: _state.value.destId
        if (activeDest != null) {
            refreshRouteFor(activeDest)
        }
        if (_state.value.online && _state.value.profile?.driverApproved == true) {
            viewModelScope.launch {
                cloudRepo.updateDriverPresence(online = true, lat = lat, lng = lng)
                _state.value.activeDriverRide?.let { job ->
                    cloudRepo.updateDriverLocationOnRide(job.id, lat, lng)
                }
            }
        }
    }

    fun notifyLocationDenied() {
        val t = stringsFor(_state.value.lang)
        _events.tryEmit(FahrEvent.ShowMessage(message = t.locationDenied))
    }

    fun requestRide() {
        val s = _state.value
        val destId = s.destId ?: return
        if (s.ride != null) return
        val dest = placeById(destId, s.savedPlaces) ?: return
        val pickup = s.currentPickup()
        val selectedKind = if (s.flags.isKindEnabled(s.kind)) s.kind else s.flags.defaultKind()
        val quote = quoteFor(
            destId = destId,
            kind = selectedKind,
            pickup = pickup,
            savedPlaces = s.savedPlaces,
            routeOverride = s.activeRoute,
            flags = s.flags,
        )
        val riderName = s.profile?.fullName?.ifBlank { s.userDisplayName } ?: s.userDisplayName.ifBlank { "Fahrgast" }

        viewModelScope.launch {
            val result = cloudRepo.requestRide(
                riderName = riderName,
                kind = selectedKind,
                pickup = pickup,
                dest = dest,
                quote = quote,
            )
            result.onFailure { err ->
                _events.tryEmit(FahrEvent.ShowMessage(err.localizedMessage ?: "Failed to request ride"))
            }
        }
    }

    fun cancelRide() {
        val activeRide = _state.value.ride ?: return
        val t = stringsFor(_state.value.lang)
        viewModelScope.launch {
            val result = cloudRepo.updateRideStatus(activeRide.id, RideStatus.CANCELLED)
            result.onSuccess {
                closeChat()
                _events.tryEmit(FahrEvent.ShowMessage(message = t.rideCancelled))
            }.onFailure { err ->
                _events.tryEmit(FahrEvent.ShowMessage(err.localizedMessage ?: "Failed to cancel ride"))
            }
        }
    }

    fun rateTrip(id: String, rating: Int) {
        viewModelScope.launch {
            val result = cloudRepo.rateRide(id, rating)
            result.onFailure { err ->
                _events.tryEmit(FahrEvent.ShowMessage(err.localizedMessage ?: "Failed to save rating"))
            }
        }
    }

    fun saveRiderAccount(fullName: String, phone: String) {
        val r = roleStringsFor(_state.value.lang)
        viewModelScope.launch {
            val result = cloudRepo.saveRiderAccount(fullName = fullName, phone = phone)
            result.onSuccess {
                _events.tryEmit(FahrEvent.ShowMessage(r.profileAccountSaved))
            }.onFailure { err ->
                _events.tryEmit(FahrEvent.ShowMessage(err.localizedMessage ?: "Failed to update account"))
            }
        }
    }

    fun saveDriverProfile(
        fullName: String,
        phone: String,
        car: String,
        plate: String,
        vehicleKind: RideKind,
        homeBase: String,
        ordnungsnummer: String,
    ) {
        val s = _state.value
        val t = stringsFor(s.lang)
        val allowedKind = if (s.flags.isKindEnabled(vehicleKind)) vehicleKind else s.flags.defaultKind()
        viewModelScope.launch {
            val result = cloudRepo.saveUserProfile(
                fullName = fullName,
                phone = phone,
                email = s.userEmail,
                car = car,
                plate = plate,
                vehicleKind = allowedKind,
                homeBase = homeBase,
                ordnungsnummer = ordnungsnummer,
                existingProfile = s.profile,
            )
            result.onSuccess {
                _events.tryEmit(FahrEvent.ShowMessage(t.driveProfileSaved))
            }.onFailure { err ->
                _events.tryEmit(FahrEvent.ShowMessage(err.localizedMessage ?: "Failed to save profile"))
            }
        }
    }

    fun submitDriverVerification(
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
    ) {
        val s = _state.value
        val r = roleStringsFor(s.lang)
        if (fullName.isBlank() || car.isBlank() || plate.isBlank() ||
            pScheinNumber.isBlank() || concessionNumber.isBlank()
        ) {
            _events.tryEmit(FahrEvent.ShowMessage(r.verifyFieldsRequired))
            return
        }
        val allowedKind = if (s.flags.isKindEnabled(vehicleKind)) vehicleKind else s.flags.defaultKind()
        viewModelScope.launch {
            val result = cloudRepo.submitDriverVerification(
                fullName = fullName,
                phone = phone,
                car = car,
                plate = plate,
                vehicleKind = allowedKind,
                homeBase = homeBase,
                pScheinNumber = pScheinNumber,
                pScheinExpiry = pScheinExpiry,
                concessionNumber = concessionNumber,
                ordnungsnummer = ordnungsnummer,
            )
            result.onSuccess {
                _events.tryEmit(FahrEvent.ShowMessage(r.verifySubmittedToast))
            }.onFailure { err ->
                _events.tryEmit(FahrEvent.ShowMessage(err.localizedMessage ?: "Failed to submit application"))
            }
        }
    }

    fun setOnline(online: Boolean) {
        val s = _state.value
        val t = stringsFor(s.lang)
        val profile = s.profile
        if (online) {
            if (profile?.driverApproved != true) {
                _events.tryEmit(FahrEvent.ShowMessage(roleStringsFor(s.lang).verifySubtitle))
                return
            }
            if (!profile.hasVehicleDetails()) {
                _events.tryEmit(FahrEvent.ShowMessage(t.driveVehicleRequired))
                return
            }
            val needsHomeBase = profile.fleetKind() != RideKind.TAXI && s.flags.rueckkehrpflichtEnabled
            if (needsHomeBase && !profile.hasHomeBase()) {
                _events.tryEmit(FahrEvent.ShowMessage(t.driveHomeBaseRequired))
                return
            }
        }
        val pickup = s.currentPickup()
        viewModelScope.launch {
            val result = cloudRepo.updateDriverPresence(
                online = online,
                lat = pickup.lat,
                lng = pickup.lng,
            )
            result.onFailure { err ->
                _events.tryEmit(FahrEvent.ShowMessage(err.localizedMessage ?: "Failed to update online status"))
            }
        }
    }

    fun acceptRequest(rideId: String? = null) {
        val s = _state.value
        val targetId = rideId ?: s.selectedRequestId ?: s.request?.id ?: return
        val req = s.openRequests.firstOrNull { it.id == targetId } ?: s.request ?: return
        val profile = s.profile ?: return
        if (!profile.driverApproved) return
        val t = stringsFor(s.lang)
        val pickup = s.currentPickup()
        val lat = profile.driverLat ?: pickup.lat
        val lng = profile.driverLng ?: pickup.lng

        viewModelScope.launch {
            val result = cloudRepo.acceptRide(
                rideId = req.id,
                profile = profile,
                lat = lat,
                lng = lng,
            )
            result.onSuccess {
                _events.tryEmit(FahrEvent.ShowMessage(t.driveAcceptedToast(req.to)))
                if (profile.returningToBase) {
                    cloudRepo.clearReturningToBase()
                }
            }.onFailure { err ->
                _events.tryEmit(FahrEvent.ShowMessage(err.localizedMessage ?: "Ride already taken"))
            }
        }
    }

    fun declineRequest(rideId: String? = null) {
        val s = _state.value
        val targetId = rideId ?: s.selectedRequestId ?: s.request?.id ?: return
        val t = stringsFor(s.lang)
        viewModelScope.launch {
            val result = cloudRepo.declineRide(targetId)
            result.onSuccess {
                _events.tryEmit(FahrEvent.ShowMessage(t.drivePassedOn))
            }.onFailure { err ->
                _events.tryEmit(FahrEvent.ShowMessage(err.localizedMessage ?: "Could not decline request"))
            }
        }
    }

    fun markDriverPickedUp() {
        val job = _state.value.activeDriverRide ?: return
        viewModelScope.launch {
            val result = cloudRepo.updateRideStatus(job.id, RideStatus.ONBOARD)
            result.onFailure { err ->
                _events.tryEmit(FahrEvent.ShowMessage(err.localizedMessage ?: "Failed to update status"))
            }
        }
    }

    fun completeActiveDriverRide() {
        val s = _state.value
        val job = s.activeDriverRide ?: return
        val t = stringsFor(s.lang)
        val profile = s.profile
        val shouldReturnToBase = profile != null &&
            profile.fleetKind() != RideKind.TAXI &&
            s.flags.rueckkehrpflichtEnabled &&
            s.openRequests.isEmpty()

        viewModelScope.launch {
            val result = cloudRepo.updateRideStatus(job.id, RideStatus.COMPLETED)
            result.onSuccess {
                closeChat()
                _events.tryEmit(FahrEvent.ShowMessage(t.driveCompletedToast))
                if (shouldReturnToBase) {
                    cloudRepo.updateDriverPresence(online = true, returningToBase = true)
                }
            }.onFailure { err ->
                _events.tryEmit(FahrEvent.ShowMessage(err.localizedMessage ?: "Failed to complete ride"))
            }
        }
    }

    fun confirmReturnedToBase() {
        viewModelScope.launch {
            val result = cloudRepo.clearReturningToBase()
            result.onFailure { err ->
                _events.tryEmit(FahrEvent.ShowMessage(err.localizedMessage ?: "Failed to clear status"))
            }
        }
    }

    fun openChat(rideId: String) {
        if (rideId.isBlank()) return
        if (_state.value.chatRideId == rideId && chatJob?.isActive == true) return
        chatJob?.cancel()
        _state.update { it.copy(chatRideId = rideId, chatMessages = emptyList()) }
        chatJob = viewModelScope.launch {
            cloudRepo.observeRideMessages(currentUserId, rideId)
                .catch { err ->
                    unwrapFirestoreError(err, "ride chat")
                }
                .collect { messages ->
                    _state.update { s ->
                        if (s.chatRideId == rideId) s.copy(chatMessages = messages) else s
                    }
                }
        }
    }

    fun closeChat() {
        chatJob?.cancel()
        chatJob = null
        _state.update { it.copy(chatRideId = null, chatMessages = emptyList()) }
    }

    fun sendChatMessage(text: String, role: AppRole) {
        val s = _state.value
        val rideId = s.chatRideId ?: return
        val r = roleStringsFor(s.lang)
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        val senderName = s.profile?.fullName?.ifBlank { s.userDisplayName }
            ?: s.userDisplayName.ifBlank { if (role == AppRole.DRIVER) "Fahrer" else "Fahrgast" }
        viewModelScope.launch {
            val result = cloudRepo.sendRideMessage(
                rideId = rideId,
                senderRole = role,
                senderName = senderName,
                text = trimmed,
            )
            result.onFailure {
                _events.tryEmit(FahrEvent.ShowMessage(r.chatSendError))
            }
        }
    }

    override fun onCleared() {
        stopCloudStreams()
        routeFetchJob?.cancel()
        approachRouteFetchJob?.cancel()
        searchJob?.cancel()
        super.onCleared()
    }

    private companion object {
        const val TAG = "FahrVM"
    }
}
