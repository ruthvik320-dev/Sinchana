package com.example.data.firebase

import android.content.Context
import com.example.R
import com.example.data.model.BloodRequest
import com.example.data.model.BloodType
import com.example.data.model.DonationPledge
import com.example.data.model.DonationStation
import com.example.data.model.DonorProfile
import com.example.data.model.EligibilityEvaluator
import com.example.data.model.RequestStatus
import com.example.data.model.RequestUrgency
import com.example.data.model.ScreeningEvaluation
import com.example.data.model.ScreeningQuizAnswers
import com.example.data.model.ScreeningRecord
import com.example.data.model.SmsAlertRecord
import com.example.data.model.SmsAlertStatus
import com.example.data.network.TwilioSendResult
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class BloodRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    fun observeDonorProfile(userId: String): Flow<DonorProfile?> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "donors/$userId"
        emitAll(
            db.collection("donors").document(userId)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            DonorProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else {
                        null
                    }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.GET, path, userId)
                    throw error
                }
        )
    }

    fun observeScreeningHistory(userId: String): Flow<List<ScreeningRecord>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId/screenings"
        emitAll(
            db.collection("users").document(userId).collection("screenings")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ScreeningRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    fun observeActiveBloodRequests(): Flow<List<BloodRequest>> = flow {
        val uid = requireUserId()
        val path = "blood_requests"
        emitAll(
            db.collection("blood_requests")
                .whereEqualTo("active", true)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        BloodRequest::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(
                        compareBy<BloodRequest> { urgencyRank(it.urgency) }
                            .thenByDescending { it.createdAt?.seconds ?: 0L }
                    )
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeMyBloodRequests(userId: String): Flow<List<BloodRequest>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "blood_requests"
        emitAll(
            db.collection("blood_requests")
                .whereEqualTo("requesterId", userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        BloodRequest::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    fun observeMyPledges(userId: String): Flow<List<DonationPledge>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "pledges"
        emitAll(
            db.collectionGroup("pledges")
                .whereEqualTo("donorId", userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        DonationPledge::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    fun observeStations(): Flow<List<DonationStation>> = flow {
        val uid = requireUserId()
        val path = "stations"
        emitAll(
            db.collection("stations")
                .whereEqualTo("publicListed", true)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        DonationStation::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.city.lowercase() }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeSmsAlerts(userId: String): Flow<List<SmsAlertRecord>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId/sms_alerts"
        emitAll(
            db.collection("users").document(userId).collection("sms_alerts")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        SmsAlertRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    suspend fun submitScreeningQuiz(answers: ScreeningQuizAnswers): Result<ScreeningEvaluation> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/screenings"
        return try {
            val uid = requireUserId()
            val evaluation = EligibilityEvaluator.evaluate(answers)
            val docRef = db.collection("users").document(uid).collection("screenings").document()
            docPath = docRef.path

            val payload = mapOf(
                "userId" to uid,
                "ageYears" to answers.ageYears.coerceIn(1, 120).toLong(),
                "weightKg" to answers.weightKg.coerceIn(10, 300).toLong(),
                "recentTravelRisk" to answers.recentTravelRisk,
                "medicalConditionRisk" to answers.medicalConditionRisk,
                "recentDonationWithin56Days" to answers.recentDonationWithin56Days,
                "eligible" to evaluation.eligible,
                "deferralReason" to evaluation.summaryReason.take(200),
                "createdAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(evaluation)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveDonorProfile(
        fullName: String,
        bloodType: BloodType,
        city: String,
        phone: String,
        ageYears: Int,
        weightKg: Int,
        screeningPassed: Boolean,
        availableToDonate: Boolean,
        smsAlertsEnabled: Boolean,
        existingProfile: DonorProfile?
    ): Result<Unit> {
        var docPath = "donors/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            require(screeningPassed) { "You must pass the pre-screening health questionnaire first." }
            val trimmedName = fullName.trim()
            val trimmedCity = city.trim()
            val trimmedPhone = phone.trim()
            require(trimmedName.length in 2..80) { "Full name must be 2 to 80 characters." }
            require(trimmedCity.length in 2..60) { "City name must be 2 to 60 characters." }
            require(trimmedPhone.length in 7..20) { "Phone number must be 7 to 20 characters." }
            require(ageYears in 18..65) { "Donor age must be between 18 and 65." }
            require(weightKg in 50..250) { "Donor weight must be at least 50 kg." }

            val docRef = db.collection("donors").document(uid)
            docPath = docRef.path

            if (existingProfile == null || existingProfile.createdAt == null) {
                val createPayload = mapOf(
                    "userId" to uid,
                    "fullName" to trimmedName,
                    "bloodType" to bloodType.label,
                    "city" to trimmedCity,
                    "phone" to trimmedPhone,
                    "age" to ageYears.toLong(),
                    "weightKg" to weightKg.toLong(),
                    "screeningPassed" to true,
                    "availableToDonate" to availableToDonate,
                    "smsAlertsEnabled" to smsAlertsEnabled,
                    "totalDonations" to 0L,
                    "lastScreenedAt" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(createPayload).await()
            } else {
                val updatePayload = mapOf(
                    "fullName" to trimmedName,
                    "bloodType" to bloodType.label,
                    "city" to trimmedCity,
                    "phone" to trimmedPhone,
                    "age" to ageYears.toLong(),
                    "weightKg" to weightKg.toLong(),
                    "screeningPassed" to true,
                    "availableToDonate" to availableToDonate,
                    "smsAlertsEnabled" to smsAlertsEnabled,
                    "totalDonations" to existingProfile.totalDonations,
                    "lastScreenedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.update(updatePayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleDonorAvailability(available: Boolean): Result<Unit> {
        var docPath = "donors/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("donors").document(uid)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "availableToDonate" to available,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleSmsAlerts(enabled: Boolean): Result<Unit> {
        var docPath = "donors/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("donors").document(uid)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "smsAlertsEnabled" to enabled,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveSmsAlertLog(
        request: BloodRequest,
        sendResult: TwilioSendResult,
        alreadyExists: Boolean
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/sms_alerts/${request.id}"
        return try {
            val uid = requireUserId()
            require(request.id.isNotBlank()) { "Request ID cannot be blank." }
            val docRef = db.collection("users").document(uid)
                .collection("sms_alerts").document(request.id)
            docPath = docRef.path

            val (status, sid, detail) = when (sendResult) {
                is TwilioSendResult.Sent -> Triple(SmsAlertStatus.SENT.name, sendResult.sid.take(80), "")
                is TwilioSendResult.Unconfigured -> Triple(SmsAlertStatus.UNCONFIGURED.name, "", sendResult.reason.take(200))
                is TwilioSendResult.Failed -> Triple(SmsAlertStatus.FAILED.name, "", sendResult.errorMessage.take(200))
            }

            if (alreadyExists) {
                docRef.update(
                    mapOf(
                        "status" to status,
                        "providerSid" to sid,
                        "errorDetail" to detail,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "requestId" to request.id,
                        "city" to request.city.take(60),
                        "hospitalName" to request.hospitalName.take(80),
                        "bloodType" to BloodType.fromLabel(request.bloodType).label,
                        "recipientMasked" to sendResult.recipientMasked.take(32),
                        "messagePreview" to sendResult.messageBody.take(320),
                        "status" to status,
                        "providerSid" to sid,
                        "errorDetail" to detail,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun createBloodRequest(
        requesterName: String,
        hospitalName: String,
        city: String,
        bloodType: BloodType,
        urgency: RequestUrgency,
        unitsNeeded: Int,
        notes: String
    ): Result<BloodRequest> {
        var docPath = "blood_requests"
        return try {
            val uid = requireUserId()
            val cleanRequester = requesterName.trim().ifBlank { "Hospital Coordinator" }.take(60)
            val cleanHospital = hospitalName.trim()
            val cleanCity = city.trim()
            val cleanNotes = notes.trim().take(240)
            require(cleanHospital.length in 2..80) { "Hospital name must be 2 to 80 characters." }
            require(cleanCity.length in 2..60) { "City name must be 2 to 60 characters." }
            require(unitsNeeded in 1..20) { "Units needed must be between 1 and 20." }

            val docRef = db.collection("blood_requests").document()
            docPath = docRef.path
            val payload = mapOf(
                "requesterId" to uid,
                "requesterName" to cleanRequester,
                "hospitalName" to cleanHospital,
                "city" to cleanCity,
                "bloodType" to bloodType.label,
                "urgency" to urgency.name,
                "unitsNeeded" to unitsNeeded.toLong(),
                "unitsFulfilled" to 0L,
                "pledgeCount" to 0L,
                "status" to RequestStatus.OPEN.name,
                "active" to true,
                "notes" to cleanNotes,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(
                BloodRequest(
                    id = docRef.id,
                    requesterId = uid,
                    requesterName = cleanRequester,
                    hospitalName = cleanHospital,
                    city = cleanCity,
                    bloodType = bloodType.label,
                    urgency = urgency.name,
                    unitsNeeded = unitsNeeded.toLong(),
                    unitsFulfilled = 0L,
                    pledgeCount = 0L,
                    status = RequestStatus.OPEN.name,
                    active = true,
                    notes = cleanNotes
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun pledgeToRequest(
        request: BloodRequest,
        donorName: String,
        donorBloodType: String
    ): Result<Unit> {
        var docPath = "blood_requests/${request.id}"
        return try {
            val uid = requireUserId()
            require(request.id.isNotBlank()) { "Request ID cannot be blank." }
            require(request.active && request.unitsFulfilled < request.unitsNeeded) {
                "This blood request has already been fulfilled."
            }
            val cleanDonorName = donorName.trim().ifBlank { "Verified Donor" }.take(60)
            val validBlood = BloodType.fromLabel(donorBloodType).label

            val requestRef = db.collection("blood_requests").document(request.id)
            val pledgeRef = requestRef.collection("pledges").document(uid)
            docPath = pledgeRef.path

            val newUnitsFulfilled = request.unitsFulfilled + 1L
            val newPledgeCount = request.pledgeCount + 1L
            val nextStatus = if (newUnitsFulfilled >= request.unitsNeeded) {
                RequestStatus.FULFILLED
            } else {
                RequestStatus.IN_PROGRESS
            }

            val batch = db.batch()
            batch.set(
                pledgeRef,
                mapOf(
                    "requestId" to request.id,
                    "requesterId" to request.requesterId,
                    "donorId" to uid,
                    "donorName" to cleanDonorName,
                    "donorBloodType" to validBlood,
                    "hospitalName" to request.hospitalName,
                    "city" to request.city,
                    "status" to "PLEDGED",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                requestRef,
                mapOf(
                    "unitsFulfilled" to newUnitsFulfilled,
                    "pledgeCount" to newPledgeCount,
                    "status" to nextStatus.name,
                    "active" to (nextStatus != RequestStatus.FULFILLED),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateRequestStatus(requestId: String, newStatus: RequestStatus): Result<Unit> {
        var docPath = "blood_requests/$requestId"
        return try {
            requireUserId()
            require(requestId.isNotBlank()) { "Request ID cannot be blank." }
            val docRef = db.collection("blood_requests").document(requestId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "status" to newStatus.name,
                    "active" to (newStatus == RequestStatus.OPEN || newStatus == RequestStatus.IN_PROGRESS),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun createStation(
        name: String,
        city: String,
        address: String,
        latitude: Double,
        longitude: Double,
        hours: String,
        contactLabel: String,
        unitsByType: Map<BloodType, Int>
    ): Result<Unit> {
        var docPath = "stations"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim()
            val cleanCity = city.trim()
            val cleanAddress = address.trim()
            val cleanHours = hours.trim().ifBlank { "08:00 AM - 08:00 PM" }.take(60)
            val cleanContact = contactLabel.trim().ifBlank { "Station Desk" }.take(40)
            require(cleanName.length in 2..80) { "Station name must be 2 to 80 characters." }
            require(cleanCity.length in 2..60) { "Station city name must be 2 to 60 characters." }
            require(cleanAddress.length in 4..120) { "Address must be 4 to 120 characters." }
            require(latitude in -90.0..90.0 && longitude in -180.0..180.0) {
                "Coordinates must be valid latitude and longitude."
            }

            val availableTypes = BloodType.entries
                .filter { (unitsByType[it] ?: 0) > 0 }
                .map { it.label }

            val docRef = db.collection("stations").document()
            docPath = docRef.path
            val payload = mapOf(
                "createdBy" to uid,
                "name" to cleanName,
                "city" to cleanCity,
                "address" to cleanAddress,
                "latitude" to latitude,
                "longitude" to longitude,
                "hours" to cleanHours,
                "contactLabel" to cleanContact,
                "availableBloodTypes" to availableTypes,
                "unitsOPlus" to (unitsByType[BloodType.O_POS] ?: 0).coerceIn(0, 500).toLong(),
                "unitsOMinus" to (unitsByType[BloodType.O_NEG] ?: 0).coerceIn(0, 500).toLong(),
                "unitsAPlus" to (unitsByType[BloodType.A_POS] ?: 0).coerceIn(0, 500).toLong(),
                "unitsAMinus" to (unitsByType[BloodType.A_NEG] ?: 0).coerceIn(0, 500).toLong(),
                "unitsBPlus" to (unitsByType[BloodType.B_POS] ?: 0).coerceIn(0, 500).toLong(),
                "unitsBMinus" to (unitsByType[BloodType.B_NEG] ?: 0).coerceIn(0, 500).toLong(),
                "unitsABPlus" to (unitsByType[BloodType.AB_POS] ?: 0).coerceIn(0, 500).toLong(),
                "unitsABMinus" to (unitsByType[BloodType.AB_NEG] ?: 0).coerceIn(0, 500).toLong(),
                "publicListed" to true,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun seedInitialDirectoryIfEmpty(): Result<Unit> {
        return try {
            val uid = requireUserId()
            val existingStations = db.collection("stations")
                .whereEqualTo("publicListed", true)
                .limit(1)
                .get()
                .await()

            if (!existingStations.isEmpty) {
                return Result.success(Unit)
            }

            val batch = db.batch()
            val starterStations = listOf(
                StationSeed(
                    id = "station_sf_mission",
                    name = "Mission Bay Blood Center",
                    city = "San Francisco",
                    address = "550 16th St, San Francisco, CA",
                    lat = 37.7676,
                    lon = -122.3911,
                    hours = "07:30 AM – 07:30 PM",
                    contact = "(415) 555-0142",
                    oPos = 22, oNeg = 8, aPos = 18, aNeg = 5, bPos = 11, bNeg = 3, abPos = 6, abNeg = 2
                ),
                StationSeed(
                    id = "station_seattle_first_hill",
                    name = "First Hill Regional Blood Hub",
                    city = "Seattle",
                    address = "921 Terry Ave, Seattle, WA",
                    lat = 47.6085,
                    lon = -122.3238,
                    hours = "08:00 AM – 06:30 PM",
                    contact = "(206) 555-0188",
                    oPos = 16, oNeg = 11, aPos = 14, aNeg = 4, bPos = 9, bNeg = 2, abPos = 4, abNeg = 1
                ),
                StationSeed(
                    id = "station_austin_central",
                    name = "Central Texas Donor Station",
                    city = "Austin",
                    address = "4300 N Lamar Blvd, Austin, TX",
                    lat = 30.3118,
                    lon = -97.7389,
                    hours = "08:00 AM – 08:00 PM",
                    contact = "(512) 555-0164",
                    oPos = 25, oNeg = 6, aPos = 19, aNeg = 7, bPos = 12, bNeg = 4, abPos = 5, abNeg = 2
                ),
                StationSeed(
                    id = "station_chicago_loop",
                    name = "Lakefront Medical Blood Bank",
                    city = "Chicago",
                    address = "251 E Huron St, Chicago, IL",
                    lat = 41.8949,
                    lon = -87.6213,
                    hours = "07:00 AM – 07:00 PM",
                    contact = "(312) 555-0193",
                    oPos = 20, oNeg = 9, aPos = 15, aNeg = 6, bPos = 13, bNeg = 5, abPos = 7, abNeg = 3
                ),
                StationSeed(
                    id = "station_nyc_midtown",
                    name = "Midtown East Blood Station",
                    city = "New York",
                    address = "310 E 67th St, New York, NY",
                    lat = 40.7654,
                    lon = -73.9602,
                    hours = "07:30 AM – 08:30 PM",
                    contact = "(212) 555-0117",
                    oPos = 30, oNeg = 10, aPos = 24, aNeg = 8, bPos = 17, bNeg = 4, abPos = 9, abNeg = 3
                ),
                StationSeed(
                    id = "station_boston_longwood",
                    name = "Longwood Clinical Blood Pavilion",
                    city = "Boston",
                    address = "300 Longwood Ave, Boston, MA",
                    lat = 42.3376,
                    lon = -71.1060,
                    hours = "08:00 AM – 07:00 PM",
                    contact = "(617) 555-0135",
                    oPos = 17, oNeg = 7, aPos = 21, aNeg = 5, bPos = 10, bNeg = 3, abPos = 6, abNeg = 2
                )
            )

            starterStations.forEach { st ->
                val available = buildList {
                    if (st.oPos > 0) add("O+")
                    if (st.oNeg > 0) add("O-")
                    if (st.aPos > 0) add("A+")
                    if (st.aNeg > 0) add("A-")
                    if (st.bPos > 0) add("B+")
                    if (st.bNeg > 0) add("B-")
                    if (st.abPos > 0) add("AB+")
                    if (st.abNeg > 0) add("AB-")
                }
                batch.set(
                    db.collection("stations").document(st.id),
                    mapOf(
                        "createdBy" to uid,
                        "name" to st.name,
                        "city" to st.city,
                        "address" to st.address,
                        "latitude" to st.lat,
                        "longitude" to st.lon,
                        "hours" to st.hours,
                        "contactLabel" to st.contact,
                        "availableBloodTypes" to available,
                        "unitsOPlus" to st.oPos.toLong(),
                        "unitsOMinus" to st.oNeg.toLong(),
                        "unitsAPlus" to st.aPos.toLong(),
                        "unitsAMinus" to st.aNeg.toLong(),
                        "unitsBPlus" to st.bPos.toLong(),
                        "unitsBMinus" to st.bNeg.toLong(),
                        "unitsABPlus" to st.abPos.toLong(),
                        "unitsABMinus" to st.abNeg.toLong(),
                        "publicListed" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            val existingRequests = db.collection("blood_requests")
                .whereEqualTo("active", true)
                .limit(1)
                .get()
                .await()

            if (existingRequests.isEmpty) {
                val starterRequests = listOf(
                    RequestSeed(
                        id = "req_sf_ucsf_oneg",
                        requesterName = "UCSF Trauma Dispatch",
                        hospital = "UCSF Medical Center",
                        city = "San Francisco",
                        bloodType = "O-",
                        urgency = "CRITICAL",
                        unitsNeeded = 4,
                        notes = "Emergency trauma surgical reserve needed today."
                    ),
                    RequestSeed(
                        id = "req_austin_seton_apos",
                        requesterName = "Dell Seton Hematology",
                        hospital = "Dell Seton Medical Center",
                        city = "Austin",
                        bloodType = "A+",
                        urgency = "URGENT",
                        unitsNeeded = 3,
                        notes = "Scheduled oncology transfusion support."
                    ),
                    RequestSeed(
                        id = "req_chicago_nmh_bpos",
                        requesterName = "Northwestern Blood Bank",
                        hospital = "Northwestern Memorial Hospital",
                        city = "Chicago",
                        bloodType = "B+",
                        urgency = "STANDARD",
                        unitsNeeded = 2,
                        notes = "Routine cardiac surgery blood stock replenishment."
                    )
                )
                starterRequests.forEach { req ->
                    batch.set(
                        db.collection("blood_requests").document(req.id),
                        mapOf(
                            "requesterId" to uid,
                            "requesterName" to req.requesterName,
                            "hospitalName" to req.hospital,
                            "city" to req.city,
                            "bloodType" to req.bloodType,
                            "urgency" to req.urgency,
                            "unitsNeeded" to req.unitsNeeded.toLong(),
                            "unitsFulfilled" to 0L,
                            "pledgeCount" to 0L,
                            "status" to "OPEN",
                            "active" to true,
                            "notes" to req.notes,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "stations")
            Result.failure(e)
        }
    }

    private fun urgencyRank(raw: String): Int = when (RequestUrgency.fromRaw(raw)) {
        RequestUrgency.CRITICAL -> 0
        RequestUrgency.URGENT -> 1
        RequestUrgency.STANDARD -> 2
    }

    private fun logStreamErrorIfActive(
        error: Throwable,
        operationType: OperationType,
        path: String,
        expectedUid: String
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
    }

    private data class StationSeed(
        val id: String,
        val name: String,
        val city: String,
        val address: String,
        val lat: Double,
        val lon: Double,
        val hours: String,
        val contact: String,
        val oPos: Int,
        val oNeg: Int,
        val aPos: Int,
        val aNeg: Int,
        val bPos: Int,
        val bNeg: Int,
        val abPos: Int,
        val abNeg: Int
    )

    private data class RequestSeed(
        val id: String,
        val requesterName: String,
        val hospital: String,
        val city: String,
        val bloodType: String,
        val urgency: String,
        val unitsNeeded: Int,
        val notes: String
    )
}
