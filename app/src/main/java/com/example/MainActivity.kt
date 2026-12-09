package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bloodtype
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.MonitorHeart
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.firebase.BloodRepository
import com.example.data.firebase.authStateFlow
import com.example.data.firebase.signOut
import com.example.ui.AuthScreen
import com.example.ui.BloodViewModel
import com.example.ui.CentersScreen
import com.example.ui.DonorScreen
import com.example.ui.OverviewScreen
import com.example.ui.RequestsScreen
import com.example.ui.ScreeningQuizScreen
import com.example.ui.UiState
import com.example.ui.theme.PulseLinkTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private enum class PulseTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    OVERVIEW(R.string.nav_overview, Icons.Filled.Home, Icons.Outlined.Home),
    REQUESTS(R.string.nav_requests, Icons.Filled.MonitorHeart, Icons.Outlined.MonitorHeart),
    CENTERS(R.string.nav_centers, Icons.Filled.LocationOn, Icons.Outlined.LocationOn),
    DONOR(R.string.nav_donor, Icons.Filled.Person, Icons.Outlined.Person)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PulseLinkTheme {
                PulseLinkRoot()
            }
        }
    }
}

@Composable
fun PulseLinkRoot(auth: FirebaseAuth = Firebase.auth) {
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        AuthScreen(onAuthSuccess = {})
    } else {
        key(user.uid) {
            AuthenticatedPulseApp(
                currentUserId = user.uid,
                userDisplayName = user.displayName.orEmpty()
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedPulseApp(
    currentUserId: String,
    userDisplayName: String
) {
    val viewModel: BloodViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                BloodViewModel(BloodRepository(db), currentUserId)
            }
        }
    )

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val donorProfileState by viewModel.donorProfileState.collectAsStateWithLifecycle()
    val screeningHistoryState by viewModel.screeningHistoryState.collectAsStateWithLifecycle()
    val activeRequestsState by viewModel.activeRequestsState.collectAsStateWithLifecycle()
    val myRequestsState by viewModel.myRequestsState.collectAsStateWithLifecycle()
    val myPledgesState by viewModel.myPledgesState.collectAsStateWithLifecycle()
    val smsAlertsState by viewModel.smsAlertsState.collectAsStateWithLifecycle()
    val stationsState by viewModel.stationsState.collectAsStateWithLifecycle()
    val latestScreeningEvaluation by viewModel.latestScreeningEvaluation.collectAsStateWithLifecycle()
    val isSubmitting by viewModel.isSubmitting.collectAsStateWithLifecycle()
    val feedbackMessage by viewModel.feedbackMessage.collectAsStateWithLifecycle()
    val deviceCoordinates by viewModel.deviceCoordinates.collectAsStateWithLifecycle()

    var currentTab by rememberSaveable { mutableStateOf(PulseTab.OVERVIEW) }
    var showScreeningQuiz by rememberSaveable { mutableStateOf(false) }
    var openProfileEditorAfterQuiz by rememberSaveable { mutableStateOf(false) }
    var verifiedAgePrefill by rememberSaveable { mutableStateOf<Int?>(null) }
    var verifiedWeightPrefill by rememberSaveable { mutableStateOf<Int?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(feedbackMessage) {
        feedbackMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearFeedback()
        }
    }

    if (showScreeningQuiz) {
        ScreeningQuizScreen(
            isSubmitting = isSubmitting,
            evaluationResult = latestScreeningEvaluation,
            onSubmitQuiz = { answers ->
                viewModel.submitPreScreening(answers) {}
            },
            onRetakeQuiz = {
                viewModel.resetLatestScreening()
            },
            onProceedToProfile = { age, weight ->
                verifiedAgePrefill = age
                verifiedWeightPrefill = weight
                openProfileEditorAfterQuiz = true
                showScreeningQuiz = false
                currentTab = PulseTab.DONOR
            },
            onBack = {
                showScreeningQuiz = false
            }
        )
        return
    }

    val donorProfile = (donorProfileState as? UiState.Success)?.data

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = {
                        Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                            Icon(
                                imageVector = Icons.Filled.Bloodtype,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = when (currentTab) {
                                    PulseTab.OVERVIEW -> stringResource(R.string.app_name)
                                    PulseTab.REQUESTS -> "Real-Time Requests"
                                    PulseTab.CENTERS -> "City Stations & Map"
                                    PulseTab.DONOR -> "Donor Registration"
                                },
                                style = MaterialTheme.typography.titleLarge
                            )
                        }
                    }
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar {
                        PulseTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(modifier = Modifier.fillMaxHeight()) {
                        PulseTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag("nav_rail_${tab.name.lowercase()}")
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    when (currentTab) {
                        PulseTab.OVERVIEW -> OverviewScreen(
                            userDisplayName = donorProfile?.fullName?.ifBlank { userDisplayName } ?: userDisplayName,
                            donorProfileState = donorProfileState,
                            activeRequestsState = activeRequestsState,
                            stationsState = stationsState,
                            onStartScreeningQuiz = {
                                viewModel.resetLatestScreening()
                                showScreeningQuiz = true
                            },
                            onToggleAvailability = viewModel::toggleAvailability,
                            onNavigateToRequests = { currentTab = PulseTab.REQUESTS },
                            onNavigateToCenters = { currentTab = PulseTab.CENTERS },
                            onNavigateToDonor = { currentTab = PulseTab.DONOR }
                        )

                        PulseTab.REQUESTS -> RequestsScreen(
                            currentUserId = currentUserId,
                            defaultUserName = userDisplayName,
                            donorProfile = donorProfile,
                            activeRequestsState = activeRequestsState,
                            myRequestsState = myRequestsState,
                            myPledgesState = myPledgesState,
                            isSubmitting = isSubmitting,
                            onPledgeToRequest = viewModel::pledgeToRequest,
                            onRequireScreeningForPledge = {
                                viewModel.resetLatestScreening()
                                showScreeningQuiz = true
                            },
                            onUpdateRequestStatus = viewModel::updateRequestStatus,
                            onCreateRequest = viewModel::createBloodRequest
                        )

                        PulseTab.CENTERS -> CentersScreen(
                            stationsState = stationsState,
                            deviceCoordinates = deviceCoordinates,
                            isSubmitting = isSubmitting,
                            onDeviceLocationUpdated = viewModel::updateDeviceCoordinates,
                            onCreateStation = viewModel::createStation
                        )

                        PulseTab.DONOR -> DonorScreen(
                            donorProfileState = donorProfileState,
                            screeningHistoryState = screeningHistoryState,
                            myPledgesState = myPledgesState,
                            smsAlertsState = smsAlertsState,
                            latestScreeningEvaluation = latestScreeningEvaluation,
                            defaultUserName = userDisplayName,
                            isSubmitting = isSubmitting,
                            isTwilioConfigured = viewModel.isTwilioConfigured,
                            startEditingProfile = openProfileEditorAfterQuiz,
                            prefillAge = verifiedAgePrefill,
                            prefillWeight = verifiedWeightPrefill,
                            onStartQuiz = {
                                viewModel.resetLatestScreening()
                                showScreeningQuiz = true
                            },
                            onSaveProfile = { name, blood, city, phone, age, weight, passed, available, smsAlertsEnabled, existing, onDone ->
                                viewModel.saveDonorProfile(
                                    fullName = name,
                                    bloodType = blood,
                                    city = city,
                                    phone = phone,
                                    ageYears = age,
                                    weightKg = weight,
                                    screeningPassed = passed,
                                    availableToDonate = available,
                                    smsAlertsEnabled = smsAlertsEnabled,
                                    existingProfile = existing
                                ) {
                                    openProfileEditorAfterQuiz = false
                                    onDone()
                                }
                            },
                            onToggleAvailability = viewModel::toggleAvailability,
                            onToggleSmsAlerts = viewModel::toggleSmsAlerts,
                            onRetrySmsAlert = viewModel::retrySmsAlert,
                            onSignOut = {
                                signOut(credentialManager = credentialManager, scope = scope)
                            }
                        )
                    }
                }
            }
        }
    }
}
