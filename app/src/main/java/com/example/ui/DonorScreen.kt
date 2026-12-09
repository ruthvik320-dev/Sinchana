package com.example.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LocationCity
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.BloodType
import com.example.data.model.DonationPledge
import com.example.data.model.DonorProfile
import com.example.data.model.ScreeningEvaluation
import com.example.data.model.ScreeningRecord
import com.example.data.model.SmsAlertRecord
import com.example.data.model.SmsAlertStatus

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DonorScreen(
    donorProfileState: UiState<DonorProfile?>,
    screeningHistoryState: UiState<List<ScreeningRecord>>,
    myPledgesState: UiState<List<DonationPledge>>,
    smsAlertsState: UiState<List<SmsAlertRecord>>,
    latestScreeningEvaluation: ScreeningEvaluation?,
    defaultUserName: String,
    isSubmitting: Boolean,
    isTwilioConfigured: Boolean,
    startEditingProfile: Boolean,
    prefillAge: Int?,
    prefillWeight: Int?,
    onStartQuiz: () -> Unit,
    onSaveProfile: (
        fullName: String,
        bloodType: BloodType,
        city: String,
        phone: String,
        age: Int,
        weight: Int,
        screeningPassed: Boolean,
        available: Boolean,
        smsAlertsEnabled: Boolean,
        existing: DonorProfile?,
        onDone: () -> Unit
    ) -> Unit,
    onToggleAvailability: (Boolean) -> Unit,
    onToggleSmsAlerts: (Boolean) -> Unit,
    onRetrySmsAlert: (SmsAlertRecord, String) -> Unit,
    onSignOut: () -> Unit
) {
    var editingMode by rememberSaveable(startEditingProfile) { mutableStateOf(startEditingProfile) }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 620.dp)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item { Spacer(modifier = Modifier.height(4.dp)) }

            when (donorProfileState) {
                is UiState.Loading -> {
                    item { StateLoadingCard("Loading donor registration...") }
                }

                is UiState.Error -> {
                    item { StateErrorCard(donorProfileState.message) }
                }

                is UiState.Success -> {
                    val profile = donorProfileState.data
                    val screeningHistory = (screeningHistoryState as? UiState.Success)?.data.orEmpty()
                    val latestEligibleRecord = screeningHistory.firstOrNull { it.eligible }
                    val hasPassedScreening = profile?.screeningPassed == true ||
                        latestScreeningEvaluation?.eligible == true ||
                        latestEligibleRecord != null

                    if (profile == null && !hasPassedScreening) {
                        item {
                            PreScreeningGateCard(
                                latestFailed = latestScreeningEvaluation?.takeIf { !it.eligible },
                                onStartQuiz = onStartQuiz
                            )
                        }
                    } else if (profile == null || editingMode) {
                        val verifiedAge = prefillAge
                            ?: latestScreeningEvaluation?.takeIf { it.eligible }?.answers?.ageYears
                            ?: latestEligibleRecord?.ageYears?.toInt()
                            ?: profile?.age?.toInt()
                            ?: 25
                        val verifiedWeight = prefillWeight
                            ?: latestScreeningEvaluation?.takeIf { it.eligible }?.answers?.weightKg
                            ?: latestEligibleRecord?.weightKg?.toInt()
                            ?: profile?.weightKg?.toInt()
                            ?: 65

                        item {
                            DonorProfileFormCard(
                                existingProfile = profile,
                                defaultName = profile?.fullName?.ifBlank { defaultUserName } ?: defaultUserName,
                                verifiedAge = verifiedAge,
                                verifiedWeight = verifiedWeight,
                                isSubmitting = isSubmitting,
                                onSave = { name, blood, city, phone, available, smsAlertsEnabled ->
                                    onSaveProfile(
                                        name,
                                        blood,
                                        city,
                                        phone,
                                        verifiedAge,
                                        verifiedWeight,
                                        true,
                                        available,
                                        smsAlertsEnabled,
                                        profile
                                    ) {
                                        editingMode = false
                                    }
                                },
                                onCancel = if (profile != null) {
                                    { editingMode = false }
                                } else null
                            )
                        }
                    } else {
                        item {
                            DigitalDonorCard(
                                profile = profile,
                                onToggleAvailability = onToggleAvailability,
                                onToggleSmsAlerts = onToggleSmsAlerts,
                                onEditProfile = { editingMode = true },
                                onRetakeScreening = onStartQuiz
                            )
                        }
                    }
                }
            }

            // Automated Critical City SMS Alerts
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Critical City SMS Alerts",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Surface(
                        color = if (isTwilioConfigured) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.tertiaryContainer
                        },
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.testTag("twilio_config_badge")
                    ) {
                        Text(
                            text = if (isTwilioConfigured) "Twilio Active" else "Secrets Needed",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (isTwilioConfigured) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.onTertiaryContainer
                            },
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            if (!isTwilioConfigured) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.NotificationsActive,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                            Text(
                                text = "Configure TWILIO_ACCOUNT_SID, TWILIO_AUTH_TOKEN, and TWILIO_FROM_NUMBER in the Secrets panel in AI Studio to deliver automated SMS alerts.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                    }
                }
            }

            val currentDonorPhone = (donorProfileState as? UiState.Success)?.data?.phone.orEmpty()
            when (smsAlertsState) {
                is UiState.Loading -> item { StateLoadingCard("Loading SMS alert dispatch log...") }
                is UiState.Error -> item { StateErrorCard(smsAlertsState.message) }
                is UiState.Success -> {
                    val alerts = smsAlertsState.data
                    if (alerts.isEmpty()) {
                        item {
                            EmptyStateCard(
                                title = "No critical city SMS alerts yet",
                                subtitle = "When an active CRITICAL blood request matches your city while your donor card & SMS toggle are active, an automated Twilio SMS is sent and logged here.",
                                icon = Icons.Filled.Sms
                            )
                        }
                    } else {
                        items(alerts, key = { it.id }) { alert ->
                            SmsAlertLogCard(
                                alert = alert,
                                canRetry = currentDonorPhone.isNotBlank() &&
                                    SmsAlertStatus.fromRaw(alert.status) != SmsAlertStatus.SENT,
                                isSubmitting = isSubmitting,
                                onRetry = { onRetrySmsAlert(alert, currentDonorPhone) }
                            )
                        }
                    }
                }
            }

            // My Committed Pledges
            item {
                Text(
                    text = "My Donation Pledges",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
            when (myPledgesState) {
                is UiState.Loading -> item { StateLoadingCard("Loading pledges...") }
                is UiState.Error -> item { StateErrorCard(myPledgesState.message) }
                is UiState.Success -> {
                    val pledges = myPledgesState.data
                    if (pledges.isEmpty()) {
                        item {
                            EmptyStateCard(
                                title = "No active pledges yet",
                                subtitle = "Commit to an urgent blood request on the Requests tab to track your pledge here."
                            )
                        }
                    } else {
                        items(pledges, key = { "${it.requestId}_${it.donorId}" }) { pledge ->
                            PledgeItemCard(pledge)
                        }
                    }
                }
            }

            // Pre-Screening History
            item {
                Text(
                    text = "Pre-Screening Audit Trail",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
            when (screeningHistoryState) {
                is UiState.Loading -> item { StateLoadingCard("Loading screening history...") }
                is UiState.Error -> item { StateErrorCard(screeningHistoryState.message) }
                is UiState.Success -> {
                    val records = screeningHistoryState.data
                    if (records.isEmpty()) {
                        item {
                            EmptyStateCard(
                                title = "No screenings logged",
                                subtitle = "Complete the 5-question eligibility check before registering as a donor.",
                                icon = Icons.Filled.HealthAndSafety
                            )
                        }
                    } else {
                        items(records.take(5), key = { it.id }) { record ->
                            ScreeningHistoryRow(record)
                        }
                    }
                }
            }

            item {
                OutlinedButton(
                    onClick = onSignOut,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("sign_out_button")
                ) {
                    Text("Sign out of PulseLink")
                }
                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }
}

@Composable
private fun PreScreeningGateCard(
    latestFailed: ScreeningEvaluation?,
    onStartQuiz: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            Image(
                painter = painterResource(id = R.drawable.img_donor_screening),
                contentDescription = "Donor pre-screening illustration",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(160.dp)
                    .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
            )
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Profile Locked Until Screened",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }

                Text(
                    text = "Health Pre-Screening Required",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Before completing your donor registration profile, please answer 5 quick clinical eligibility questions covering weight, age, recent travel, medical history, and donation interval.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (latestFailed != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Latest check deferred: ${latestFailed.summaryReason}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                Button(
                    onClick = onStartQuiz,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("start_prescreening_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.HealthAndSafety,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Start Pre-Screening Quiz")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DonorProfileFormCard(
    existingProfile: DonorProfile?,
    defaultName: String,
    verifiedAge: Int,
    verifiedWeight: Int,
    isSubmitting: Boolean,
    onSave: (String, BloodType, String, String, Boolean, Boolean) -> Unit,
    onCancel: (() -> Unit)?
) {
    var fullName by rememberSaveable { mutableStateOf(defaultName) }
    var selectedBloodType by rememberSaveable {
        mutableStateOf(BloodType.fromLabel(existingProfile?.bloodType).name)
    }
    var city by rememberSaveable { mutableStateOf(existingProfile?.city ?: "San Francisco") }
    var phone by rememberSaveable { mutableStateOf(existingProfile?.phone ?: "") }
    var available by rememberSaveable { mutableStateOf(existingProfile?.availableToDonate ?: true) }
    var smsAlertsEnabled by rememberSaveable {
        mutableStateOf(existingProfile?.smsAlertsEnabled ?: true)
    }
    var validationError by remember { mutableStateOf<String?>(null) }

    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.VerifiedUser,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary
                    )
                    Text(
                        text = "Pre-screening verified ($verifiedAge yrs • $verifiedWeight kg). Complete your profile below.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            Text(
                text = if (existingProfile == null) "Complete Donor Profile" else "Update Donor Profile",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )

            OutlinedTextField(
                value = fullName,
                onValueChange = { fullName = it; validationError = null },
                label = { Text("Full Name") },
                leadingIcon = { Icon(Icons.Filled.Badge, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("donor_name_input")
            )

            Text(
                text = "Blood Type",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BloodType.entries.forEach { bt ->
                    FilterChip(
                        selected = selectedBloodType == bt.name,
                        onClick = { selectedBloodType = bt.name },
                        label = {
                            Text(
                                text = bt.label,
                                fontWeight = FontWeight.Bold
                            )
                        },
                        modifier = Modifier.testTag("donor_blood_chip_${bt.name}")
                    )
                }
            }

            OutlinedTextField(
                value = city,
                onValueChange = { city = it; validationError = null },
                label = { Text("Station City Name") },
                leadingIcon = { Icon(Icons.Filled.LocationCity, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("donor_city_input")
            )

            OutlinedTextField(
                value = phone,
                onValueChange = { phone = it; validationError = null },
                label = { Text("Private Contact Phone") },
                leadingIcon = { Icon(Icons.Filled.Phone, contentDescription = null) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("donor_phone_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Available for urgent blood calls",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = "Toggle anytime from your donor card",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = available,
                    onCheckedChange = { available = it },
                    modifier = Modifier.testTag("donor_form_available_switch")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Critical city SMS alerts",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = "Send automated Twilio SMS when a critical need hits your city",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = smsAlertsEnabled,
                    onCheckedChange = { smsAlertsEnabled = it },
                    modifier = Modifier.testTag("donor_form_sms_switch")
                )
            }

            if (validationError != null) {
                StateErrorCard(validationError.orEmpty())
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (onCancel != null) {
                    OutlinedButton(
                        onClick = onCancel,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                    ) {
                        Text("Cancel")
                    }
                }
                Button(
                    onClick = {
                        when {
                            fullName.trim().length < 2 -> validationError = "Enter your full name (min 2 chars)."
                            city.trim().length < 2 -> validationError = "Enter your city name (min 2 chars)."
                            phone.trim().length < 7 -> validationError = "Enter a valid phone number (min 7 digits)."
                            else -> onSave(
                                fullName,
                                BloodType.valueOf(selectedBloodType),
                                city,
                                phone,
                                available,
                                smsAlertsEnabled
                            )
                        }
                    },
                    enabled = !isSubmitting,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1.4f)
                        .height(50.dp)
                        .testTag("save_donor_profile_button")
                ) {
                    if (isSubmitting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Text("Save Donor Profile")
                    }
                }
            }
        }
    }
}

@Composable
private fun DigitalDonorCard(
    profile: DonorProfile,
    onToggleAvailability: (Boolean) -> Unit,
    onToggleSmsAlerts: (Boolean) -> Unit,
    onEditProfile: () -> Unit,
    onRetakeScreening: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(26.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.primary,
                            MaterialTheme.colorScheme.error
                        )
                    )
                )
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "VERIFIED DONOR PASS",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f)
                    )
                    Text(
                        text = profile.fullName,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Text(
                        text = "${profile.city} • ${profile.age} yrs • ${profile.weightKg} kg",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.9f)
                    )
                }

                Surface(
                    color = MaterialTheme.colorScheme.onPrimary,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.size(58.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = profile.bloodType,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.14f),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (profile.availableToDonate) "Ready to Donate" else "Paused Availability",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Switch(
                        checked = profile.availableToDonate,
                        onCheckedChange = onToggleAvailability,
                        modifier = Modifier.testTag("donor_card_availability_switch")
                    )
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.14f),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (profile.smsAlertsEnabled) {
                                "Critical SMS Alerts On"
                            } else {
                                "Critical SMS Alerts Off"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Text(
                            text = "City: ${profile.city}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                        )
                    }
                    Switch(
                        checked = profile.smsAlertsEnabled,
                        onCheckedChange = onToggleSmsAlerts,
                        modifier = Modifier.testTag("donor_card_sms_switch")
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    onClick = onEditProfile,
                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.2f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("edit_donor_profile_button")
                ) {
                    Row(
                        modifier = Modifier.padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Edit,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Edit Profile",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                }

                Surface(
                    onClick = onRetakeScreening,
                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.2f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("recheck_screening_button")
                ) {
                    Row(
                        modifier = Modifier.padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.HealthAndSafety,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Re-Screen",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PledgeItemCard(pledge: DonationPledge) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(18.dp),
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            BloodTypeBadge(bloodType = pledge.donorBloodType)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = pledge.hospitalName,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "${pledge.city} • ${pledge.status}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = Icons.Filled.CheckCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary
            )
        }
    }
}

@Composable
private fun ScreeningHistoryRow(record: ScreeningRecord) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp),
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(
                        if (record.eligible) MaterialTheme.colorScheme.secondaryContainer
                        else MaterialTheme.colorScheme.errorContainer
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (record.eligible) Icons.Filled.CheckCircle else Icons.Filled.WarningAmber,
                    contentDescription = null,
                    tint = if (record.eligible) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(18.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (record.eligible) "Cleared Eligibility Check" else "Deferred Screening",
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    text = if (record.eligible) {
                        "Age ${record.ageYears} yrs • Weight ${record.weightKg} kg • All criteria passed"
                    } else {
                        record.deferralReason.ifBlank { "Did not meet temporary screening rules" }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SmsAlertLogCard(
    alert: SmsAlertRecord,
    canRetry: Boolean,
    isSubmitting: Boolean,
    onRetry: () -> Unit
) {
    val status = SmsAlertStatus.fromRaw(alert.status)
    val (pillBg, pillFg) = when (status) {
        SmsAlertStatus.SENT -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
        SmsAlertStatus.UNCONFIGURED -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
        SmsAlertStatus.FAILED -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
    }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("sms_alert_card_${alert.id}")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    BloodTypeBadge(
                        bloodType = alert.bloodType,
                        highlighted = true
                    )
                    Column {
                        Text(
                            text = alert.hospitalName,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${alert.city} • To ${alert.recipientMasked.ifBlank { "donor phone" }}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Surface(
                    color = pillBg,
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Text(
                        text = status.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = pillFg,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            if (alert.messagePreview.isNotBlank()) {
                Text(
                    text = alert.messagePreview,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            if (alert.providerSid.isNotBlank()) {
                Text(
                    text = "Twilio SID: ${alert.providerSid}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary
                )
            } else if (alert.errorDetail.isNotBlank()) {
                Text(
                    text = alert.errorDetail,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            if (canRetry) {
                OutlinedButton(
                    onClick = onRetry,
                    enabled = !isSubmitting,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("retry_sms_alert_${alert.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Retry SMS Dispatch")
                }
            }
        }
    }
}

