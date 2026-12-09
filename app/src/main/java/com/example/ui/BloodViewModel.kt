package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.BloodRepository
import com.example.data.model.BloodRequest
import com.example.data.model.BloodType
import com.example.data.model.DonationPledge
import com.example.data.model.DonationStation
import com.example.data.model.DonorProfile
import com.example.data.model.RequestStatus
import com.example.data.model.RequestUrgency
import com.example.data.model.ScreeningEvaluation
import com.example.data.model.ScreeningQuizAnswers
import com.example.data.model.ScreeningRecord
import com.example.data.model.SmsAlertRecord
import com.example.data.network.TwilioSendResult
import com.example.data.network.TwilioSmsService
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class DeviceCoordinates(
    val latitude: Double,
    val longitude: Double
)

class BloodViewModel(
    private val repository: BloodRepository,
    val currentUserId: String,
    private val twilioSmsService: TwilioSmsService = TwilioSmsService()
) : ViewModel() {

    val isTwilioConfigured: Boolean
        get() = twilioSmsService.isConfigured()

    val donorProfileState: StateFlow<UiState<DonorProfile?>> =
        repository.observeDonorProfile(currentUserId)
            .toUiState("Failed to load donor profile")

    val screeningHistoryState: StateFlow<UiState<List<ScreeningRecord>>> =
        repository.observeScreeningHistory(currentUserId)
            .toUiState("Failed to load screening history")

    val smsAlertsState: StateFlow<UiState<List<SmsAlertRecord>>> =
        repository.observeSmsAlerts(currentUserId)
            .toUiState("Failed to load SMS alert logs")

    val activeRequestsState: StateFlow<UiState<List<BloodRequest>>> =
        repository.observeActiveBloodRequests()
            .toUiState("Failed to load blood requests")

    val myRequestsState: StateFlow<UiState<List<BloodRequest>>> =
        repository.observeMyBloodRequests(currentUserId)
            .toUiState("Failed to load your requests")

    val myPledgesState: StateFlow<UiState<List<DonationPledge>>> =
        repository.observeMyPledges(currentUserId)
            .toUiState("Failed to load your pledges")

    val stationsState: StateFlow<UiState<List<DonationStation>>> =
        repository.observeStations()
            .toUiState("Failed to load donation stations")

    private val _latestScreeningEvaluation = MutableStateFlow<ScreeningEvaluation?>(null)
    val latestScreeningEvaluation: StateFlow<ScreeningEvaluation?> = _latestScreeningEvaluation.asStateFlow()

    private val _isSubmitting = MutableStateFlow(false)
    val isSubmitting: StateFlow<Boolean> = _isSubmitting.asStateFlow()

    private val _feedbackMessage = MutableStateFlow<String?>(null)
    val feedbackMessage: StateFlow<String?> = _feedbackMessage.asStateFlow()

    private val _deviceCoordinates = MutableStateFlow<DeviceCoordinates?>(null)
    val deviceCoordinates: StateFlow<DeviceCoordinates?> = _deviceCoordinates.asStateFlow()

    private val inFlightAlertRequestIds = mutableSetOf<String>()

    init {
        viewModelScope.launch {
            repository.seedInitialDirectoryIfEmpty()
        }
        observeCriticalCityRequestsForSms()
    }

    private fun observeCriticalCityRequestsForSms() {
        viewModelScope.launch {
            combine(
                donorProfileState,
                activeRequestsState,
                smsAlertsState
            ) { donorState, requestsState, alertsState ->
                Triple(donorState, requestsState, alertsState)
            }.collectLatest { (donorState, requestsState, alertsState) ->
                val donor = (donorState as? UiState.Success)?.data ?: return@collectLatest
                val requests = (requestsState as? UiState.Success)?.data ?: return@collectLatest
                val existingAlerts = (alertsState as? UiState.Success)?.data ?: return@collectLatest

                if (!donor.screeningPassed || !donor.availableToDonate || !donor.smsAlertsEnabled) {
                    return@collectLatest
                }
                val donorCity = donor.city.trim()
                if (donorCity.isEmpty() || donor.phone.isBlank()) return@collectLatest

                val alreadyAlertedIds = existingAlerts.map { it.requestId }.toSet()
                val matchingCritical = requests.filter { req ->
                    req.active &&
                        req.urgency == RequestUrgency.CRITICAL.name &&
                        req.city.trim().equals(donorCity, ignoreCase = true) &&
                        req.id.isNotBlank() &&
                        req.id !in alreadyAlertedIds &&
                        req.id !in inFlightAlertRequestIds
                }

                for (request in matchingCritical) {
                    inFlightAlertRequestIds += request.id
                    dispatchSmsAlertInternal(
                        request = request,
                        recipientPhone = donor.phone,
                        alreadyExists = false
                    )
                }
            }
        }
    }

    private suspend fun dispatchSmsAlertInternal(
        request: BloodRequest,
        recipientPhone: String,
        alreadyExists: Boolean
    ) {
        val sendResult = twilioSmsService.sendCriticalBloodAlert(
            recipientPhone = recipientPhone,
            bloodType = request.bloodType,
            hospitalName = request.hospitalName,
            city = request.city,
            unitsNeeded = request.unitsNeeded
        )
        repository.saveSmsAlertLog(
            request = request,
            sendResult = sendResult,
            alreadyExists = alreadyExists
        )
        when (sendResult) {
            is TwilioSendResult.Sent -> {
                _feedbackMessage.value =
                    "Twilio SMS alert sent to ${sendResult.recipientMasked} for ${request.city} critical request."
            }
            is TwilioSendResult.Unconfigured -> {
                _feedbackMessage.value =
                    "Critical ${request.city} alert queued — configure Twilio secrets in AI Studio to send SMS."
            }
            is TwilioSendResult.Failed -> {
                _feedbackMessage.value =
                    "SMS alert failed for ${request.city}: ${sendResult.errorMessage}"
            }
        }
    }

    fun retrySmsAlert(alert: SmsAlertRecord, donorPhone: String) {
        viewModelScope.launch {
            _isSubmitting.value = true
            val syntheticRequest = BloodRequest(
                id = alert.requestId,
                hospitalName = alert.hospitalName,
                city = alert.city,
                bloodType = alert.bloodType,
                urgency = RequestUrgency.CRITICAL.name,
                unitsNeeded = 1L,
                active = true
            )
            dispatchSmsAlertInternal(
                request = syntheticRequest,
                recipientPhone = donorPhone,
                alreadyExists = true
            )
            _isSubmitting.value = false
        }
    }

    fun clearFeedback() {
        _feedbackMessage.value = null
    }

    fun updateDeviceCoordinates(lat: Double, lon: Double) {
        _deviceCoordinates.value = DeviceCoordinates(lat, lon)
    }

    fun submitPreScreening(
        answers: ScreeningQuizAnswers,
        onComplete: (ScreeningEvaluation) -> Unit
    ) {
        viewModelScope.launch {
            _isSubmitting.value = true
            val result = repository.submitScreeningQuiz(answers)
            _isSubmitting.value = false
            result.onSuccess { evaluation ->
                _latestScreeningEvaluation.value = evaluation
                onComplete(evaluation)
            }.onFailure { error ->
                _feedbackMessage.value = error.localizedMessage ?: "Unable to save screening result."
            }
        }
    }

    fun resetLatestScreening() {
        _latestScreeningEvaluation.value = null
    }

    fun saveDonorProfile(
        fullName: String,
        bloodType: BloodType,
        city: String,
        phone: String,
        ageYears: Int,
        weightKg: Int,
        screeningPassed: Boolean,
        availableToDonate: Boolean,
        smsAlertsEnabled: Boolean,
        existingProfile: DonorProfile?,
        onSuccess: () -> Unit
    ) {
        viewModelScope.launch {
            _isSubmitting.value = true
            val result = repository.saveDonorProfile(
                fullName = fullName,
                bloodType = bloodType,
                city = city,
                phone = phone,
                ageYears = ageYears,
                weightKg = weightKg,
                screeningPassed = screeningPassed,
                availableToDonate = availableToDonate,
                smsAlertsEnabled = smsAlertsEnabled,
                existingProfile = existingProfile
            )
            _isSubmitting.value = false
            result.onSuccess {
                _feedbackMessage.value = "Donor profile saved."
                onSuccess()
            }.onFailure { error ->
                _feedbackMessage.value = error.localizedMessage ?: "Failed to save donor profile."
            }
        }
    }

    fun toggleAvailability(available: Boolean) {
        viewModelScope.launch {
            val result = repository.toggleDonorAvailability(available)
            result.onFailure { error ->
                _feedbackMessage.value = error.localizedMessage ?: "Failed to update availability."
            }
        }
    }

    fun toggleSmsAlerts(enabled: Boolean) {
        viewModelScope.launch {
            val result = repository.toggleSmsAlerts(enabled)
            result.onSuccess {
                _feedbackMessage.value = if (enabled) {
                    "Automated Twilio SMS alerts enabled for critical requests in your city."
                } else {
                    "Automated Twilio SMS alerts paused."
                }
            }.onFailure { error ->
                _feedbackMessage.value = error.localizedMessage ?: "Failed to update SMS alert preference."
            }
        }
    }

    fun createBloodRequest(
        requesterName: String,
        hospitalName: String,
        city: String,
        bloodType: BloodType,
        urgency: RequestUrgency,
        unitsNeeded: Int,
        notes: String,
        onSuccess: () -> Unit
    ) {
        viewModelScope.launch {
            _isSubmitting.value = true
            val result = repository.createBloodRequest(
                requesterName = requesterName,
                hospitalName = hospitalName,
                city = city,
                bloodType = bloodType,
                urgency = urgency,
                unitsNeeded = unitsNeeded,
                notes = notes
            )
            _isSubmitting.value = false
            result.onSuccess { created ->
                _feedbackMessage.value = if (urgency == RequestUrgency.CRITICAL) {
                    "Critical request published for ${created.city}. Registered donors in ${created.city} are alerted via SMS."
                } else {
                    "Blood request broadcasted in real time."
                }
                onSuccess()
            }.onFailure { error ->
                _feedbackMessage.value = error.localizedMessage ?: "Unable to publish blood request."
            }
        }
    }

    fun pledgeToRequest(
        request: BloodRequest,
        donorName: String,
        donorBloodType: String
    ) {
        viewModelScope.launch {
            _isSubmitting.value = true
            val result = repository.pledgeToRequest(request, donorName, donorBloodType)
            _isSubmitting.value = false
            result.onSuccess {
                _feedbackMessage.value = "Thank you! Your donation pledge to ${request.hospitalName} is recorded."
            }.onFailure { error ->
                _feedbackMessage.value = error.localizedMessage ?: "Could not submit pledge."
            }
        }
    }

    fun updateRequestStatus(requestId: String, newStatus: RequestStatus) {
        viewModelScope.launch {
            _isSubmitting.value = true
            val result = repository.updateRequestStatus(requestId, newStatus)
            _isSubmitting.value = false
            result.onSuccess {
                _feedbackMessage.value = "Request marked ${newStatus.label}."
            }.onFailure { error ->
                _feedbackMessage.value = error.localizedMessage ?: "Failed to update status."
            }
        }
    }

    fun createStation(
        name: String,
        city: String,
        address: String,
        latitude: Double,
        longitude: Double,
        hours: String,
        contactLabel: String,
        unitsByType: Map<BloodType, Int>,
        onSuccess: () -> Unit
    ) {
        viewModelScope.launch {
            _isSubmitting.value = true
            val result = repository.createStation(
                name = name,
                city = city,
                address = address,
                latitude = latitude,
                longitude = longitude,
                hours = hours,
                contactLabel = contactLabel,
                unitsByType = unitsByType
            )
            _isSubmitting.value = false
            result.onSuccess {
                _feedbackMessage.value = "Station in $city added to live directory."
                onSuccess()
            }.onFailure { error ->
                _feedbackMessage.value = error.localizedMessage ?: "Failed to add station."
            }
        }
    }

    private fun <T> Flow<T>.toUiState(fallbackError: String): StateFlow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, fallbackError, rootError)
                emit(UiState.Error(rootError.localizedMessage ?: fallbackError))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    private companion object {
        const val TAG = "BloodViewModel"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
