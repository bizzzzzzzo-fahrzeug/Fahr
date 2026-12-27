package com.example.data.cloud

import android.content.Context
import com.example.R
import com.example.data.FeatureFlags
import com.example.data.Place
import com.example.data.RideKind
import com.example.data.RideQuote
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class FahrCloudRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id),
        ),
    )

    fun isCurrentUser(uid: String): Boolean = auth.currentUser?.uid == uid

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    private fun <T> Flow<T>.logFirestoreErrors(
        uid: String,
        operation: OperationType,
        path: String,
    ): Flow<T> = catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        // Suppress expected teardown errors fired as Firebase.auth signs out.
        if (auth.currentUser?.uid != uid) return@catch
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null) {
            handleFirestoreError(exceptionToLog, operation, path)
        }
        throw error
    }

    /** Real-time feature flags; safely defaults to Licensed Taxi launch config if doc is absent. */
    fun observeFeatureFlags(uid: String): Flow<FeatureFlags> = flow {
        require(uid.isNotBlank()) { "Authenticated UID required for feature flags" }
        val docRef = db.collection("config").document("app_features")
        emitAll(
            docRef.snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(FeatureFlags::class.java) ?: FeatureFlags.LAUNCH_DEFAULT
                    } else {
                        FeatureFlags.LAUNCH_DEFAULT
                    }
                }
                .logFirestoreErrors(uid, OperationType.GET, docRef.path),
        )
    }

    fun observeUserProfile(uid: String): Flow<UserProfile?> = flow {
        require(uid.isNotBlank()) { "Authenticated UID required for profile" }
        val docRef = db.collection("users").document(uid)
        emitAll(
            docRef.snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else {
                        null
                    }
                }
                .logFirestoreErrors(uid, OperationType.GET, docRef.path),
        )
    }

    suspend fun ensureProfileExists(
        displayName: String,
        email: String,
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
            docPath = docRef.path
            val snap = docRef.get().await()
            if (!snap.exists()) {
                // Online self-signup creates Rider accounts only; driverApproved is admin-managed.
                val payload = mapOf<String, Any>(
                    "fullName" to displayName.trim().ifBlank { "Fahrgast" }.take(80),
                    "email" to email.trim().take(120),
                    "car" to "",
                    "plate" to "",
                    "vehicleKind" to RideKind.TAXI.wireName,
                    "driverApproved" to false,
                    "driverApprovalStatus" to DriverApprovalStatus.NONE.wireName,
                    "online" to false,
                    "returningToBase" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveRiderAccount(
        fullName: String,
        phone: String,
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
            docPath = docRef.path
            val updates = mapOf<String, Any>(
                "fullName" to fullName.trim().take(80),
                "phone" to phone.trim().take(40),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveUserProfile(
        fullName: String,
        phone: String,
        email: String,
        car: String,
        plate: String,
        vehicleKind: RideKind,
        homeBase: String,
        ordnungsnummer: String = "",
        homeBaseLat: Double? = null,
        homeBaseLng: Double? = null,
        existingProfile: UserProfile?,
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val safeName = fullName.trim().take(80)
            val safePhone = phone.trim().take(40)
            val safeEmail = (existingProfile?.email?.ifBlank { email } ?: email).trim().take(120)
            val safeCar = car.trim().take(80)
            val safePlate = plate.trim().uppercase().take(24)
            val safeHomeBase = homeBase.trim().take(140)
            val safeOrdnung = ordnungsnummer.trim().take(32)
            val docRef = db.collection("users").document(uid)
            docPath = docRef.path

            if (existingProfile == null) {
                val payload = buildMap<String, Any> {
                    put("fullName", safeName)
                    if (safePhone.isNotEmpty()) put("phone", safePhone)
                    put("email", safeEmail)
                    put("car", safeCar)
                    put("plate", safePlate)
                    put("vehicleKind", vehicleKind.wireName)
                    if (safeHomeBase.isNotEmpty()) put("homeBase", safeHomeBase)
                    if (safeOrdnung.isNotEmpty()) put("ordnungsnummer", safeOrdnung)
                    homeBaseLat?.let { put("homeBaseLat", it) }
                    homeBaseLng?.let { put("homeBaseLng", it) }
                    put("driverApproved", false)
                    put("driverApprovalStatus", DriverApprovalStatus.NONE.wireName)
                    put("online", false)
                    put("returningToBase", false)
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                docRef.set(payload).await()
            } else {
                val updates = buildMap<String, Any> {
                    put("fullName", safeName)
                    put("phone", safePhone)
                    put("car", safeCar)
                    put("plate", safePlate)
                    put("vehicleKind", vehicleKind.wireName)
                    put("homeBase", safeHomeBase)
                    put("ordnungsnummer", safeOrdnung)
                    homeBaseLat?.let { put("homeBaseLat", it) }
                    homeBaseLng?.let { put("homeBaseLng", it) }
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                docRef.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    /** Submits legal document references and vehicle info for manual admin review (status -> pending). */
    suspend fun submitDriverVerification(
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
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
            docPath = docRef.path
            val updates = buildMap<String, Any> {
                put("fullName", fullName.trim().take(80))
                put("phone", phone.trim().take(40))
                put("car", car.trim().take(80))
                put("plate", plate.trim().uppercase().take(24))
                put("vehicleKind", vehicleKind.wireName)
                put("homeBase", homeBase.trim().take(140))
                put("pScheinNumber", pScheinNumber.trim().take(64))
                put("pScheinExpiry", pScheinExpiry.trim().take(32))
                put("concessionNumber", concessionNumber.trim().take(64))
                put("ordnungsnummer", ordnungsnummer.trim().take(32))
                put("driverApprovalStatus", DriverApprovalStatus.PENDING.wireName)
                put("updatedAt", FieldValue.serverTimestamp())
            }
            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateDriverPresence(
        online: Boolean,
        returningToBase: Boolean? = null,
        lat: Double? = null,
        lng: Double? = null,
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
            docPath = docRef.path
            val updates = buildMap<String, Any> {
                put("online", online)
                returningToBase?.let { put("returningToBase", it) }
                lat?.let { put("driverLat", it) }
                lng?.let { put("driverLng", it) }
                put("driverSeenAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }
            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun clearReturningToBase(): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "returningToBase" to false,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    /** Aligned with firestore.rules: filters explicitly by riderId == uid. */
    fun observeRiderRides(uid: String): Flow<List<RideRecord>> = flow {
        require(uid.isNotBlank()) { "Authenticated UID required" }
        val path = "rides"
        emitAll(
            db.collection(path)
                .whereEqualTo("riderId", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(RideRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
                .logFirestoreErrors(uid, OperationType.LIST, path),
        )
    }

    /** Aligned with firestore.rules: filters explicitly by driverId == uid. */
    fun observeDriverRides(uid: String): Flow<List<RideRecord>> = flow {
        require(uid.isNotBlank()) { "Authenticated UID required" }
        val path = "rides"
        emitAll(
            db.collection(path)
                .whereEqualTo("driverId", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(RideRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
                .logFirestoreErrors(uid, OperationType.LIST, path),
        )
    }

    /** Aligned with firestore.rules: approved drivers only may query status == "requested". */
    fun observeOpenRequests(uid: String): Flow<List<RideRecord>> = flow {
        require(uid.isNotBlank()) { "Authenticated UID required" }
        val path = "rides"
        emitAll(
            db.collection(path)
                .whereEqualTo("status", RideStatus.REQUESTED.wireName)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(RideRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
                .logFirestoreErrors(uid, OperationType.LIST, path),
        )
    }

    /** Real-time participant-only chat subcollection for a ride. */
    fun observeRideMessages(uid: String, rideId: String): Flow<List<RideMessage>> = flow {
        require(uid.isNotBlank() && rideId.isNotBlank()) { "Authenticated UID and ride ID required" }
        val path = "rides/$rideId/messages"
        emitAll(
            db.collection("rides")
                .document(rideId)
                .collection("messages")
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(RideMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .logFirestoreErrors(uid, OperationType.LIST, path),
        )
    }

    suspend fun sendRideMessage(
        rideId: String,
        senderRole: AppRole,
        senderName: String,
        text: String,
    ): Result<Unit> {
        val docPath = "rides/$rideId/messages"
        return try {
            val uid = requireUserId()
            val trimmed = text.trim().take(500)
            require(rideId.isNotBlank() && trimmed.isNotEmpty()) { "Message must not be empty" }
            val payload = mapOf<String, Any>(
                "senderId" to uid,
                "senderRole" to senderRole.wireName,
                "senderName" to senderName.trim().ifBlank {
                    if (senderRole == AppRole.DRIVER) "Fahrer" else "Fahrgast"
                }.take(80),
                "text" to trimmed,
                "createdAt" to FieldValue.serverTimestamp(),
            )
            db.collection("rides")
                .document(rideId)
                .collection("messages")
                .document()
                .set(payload)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun requestRide(
        riderName: String,
        kind: RideKind,
        pickup: Place,
        dest: Place,
        quote: RideQuote,
    ): Result<String> {
        var docPath = "rides"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("rides").document()
            docPath = docRef.path
            val payload = mapOf<String, Any>(
                "riderId" to uid,
                "riderName" to riderName.trim().ifBlank { "Fahrgast" }.take(80),
                "status" to RideStatus.REQUESTED.wireName,
                "kind" to kind.wireName,
                "tariffMode" to quote.tariffMode.wireName,
                "nightTariff" to quote.nightTariff,
                "pickupName" to pickup.name.trim().ifBlank { "Mönchengladbach" }.take(120),
                "pickupLat" to pickup.lat,
                "pickupLng" to pickup.lng,
                "destId" to dest.id.take(128),
                "destName" to dest.name.trim().ifBlank { "Ziel" }.take(120),
                "destArea" to dest.area.trim().take(140),
                "destLat" to dest.lat,
                "destLng" to dest.lng,
                "km" to quote.km.coerceIn(0.0, 500.0),
                "minutes" to quote.min.coerceIn(0, 600).toLong(),
                "cents" to quote.cents.coerceIn(100, 200000).toLong(),
                "vatRate" to quote.vatRate,
                "declinedBy" to emptyList<String>(),
                "rating" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    /** Atomic transaction prevents two drivers from accepting the same open request. */
    suspend fun acceptRide(
        rideId: String,
        profile: UserProfile,
        lat: Double,
        lng: Double,
    ): Result<Unit> {
        val docPath = "rides/$rideId"
        return try {
            val uid = requireUserId()
            require(rideId.isNotBlank()) { "Ride ID must not be blank" }
            val docRef = db.collection("rides").document(rideId)
            db.runTransaction { tx ->
                val snap = tx.get(docRef)
                if (!snap.exists()) {
                    throw IllegalStateException("Ride no longer exists.")
                }
                val currentStatus = snap.getString("status")
                val existingDriverId = snap.getString("driverId")
                val riderId = snap.getString("riderId")
                if (currentStatus != RideStatus.REQUESTED.wireName || existingDriverId != null) {
                    throw IllegalStateException("Ride was already accepted by another driver.")
                }
                if (riderId == uid) {
                    throw IllegalStateException("Cannot accept your own ride request.")
                }
                tx.update(
                    docRef,
                    mapOf(
                        "status" to RideStatus.ACCEPTED.wireName,
                        "driverId" to uid,
                        "driverName" to profile.fullName.trim().ifBlank { "Fahrer" }.take(80),
                        "driverCar" to profile.car.trim().ifBlank { "Taxi" }.take(80),
                        "driverPlate" to profile.plate.trim().uppercase().take(24),
                        "driverRating" to "4,95",
                        "driverLat" to lat,
                        "driverLng" to lng,
                        "acceptedAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun declineRide(rideId: String): Result<Unit> {
        val docPath = "rides/$rideId"
        return try {
            val uid = requireUserId()
            require(rideId.isNotBlank()) { "Ride ID must not be blank" }
            db.collection("rides").document(rideId).update(
                mapOf(
                    "declinedBy" to FieldValue.arrayUnion(uid),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateRideStatus(
        rideId: String,
        status: RideStatus,
    ): Result<Unit> {
        val docPath = "rides/$rideId"
        return try {
            requireUserId()
            require(rideId.isNotBlank()) { "Ride ID must not be blank" }
            val timestampKey = when (status) {
                RideStatus.ACCEPTED -> "acceptedAt"
                RideStatus.ONBOARD -> "pickedUpAt"
                RideStatus.COMPLETED -> "completedAt"
                RideStatus.CANCELLED -> "cancelledAt"
                RideStatus.REQUESTED -> null
            }
            val updates = buildMap<String, Any> {
                put("status", status.wireName)
                timestampKey?.let { put(it, FieldValue.serverTimestamp()) }
                put("updatedAt", FieldValue.serverTimestamp())
            }
            db.collection("rides").document(rideId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateDriverLocationOnRide(
        rideId: String,
        lat: Double,
        lng: Double,
    ): Result<Unit> {
        val docPath = "rides/$rideId"
        return try {
            requireUserId()
            require(rideId.isNotBlank()) { "Ride ID must not be blank" }
            db.collection("rides").document(rideId).update(
                mapOf(
                    "driverLat" to lat,
                    "driverLng" to lng,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun rateRide(rideId: String, rating: Int): Result<Unit> {
        val docPath = "rides/$rideId"
        return try {
            requireUserId()
            require(rideId.isNotBlank()) { "Ride ID must not be blank" }
            val safeRating = rating.coerceIn(1, 5).toLong()
            db.collection("rides").document(rideId).update(
                mapOf(
                    "rating" to safeRating,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }
}
