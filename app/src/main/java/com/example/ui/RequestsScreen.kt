package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.LocationCity
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.model.BloodRequest
import com.example.data.model.BloodType
import com.example.data.model.DonationPledge
import com.example.data.model.DonorProfile
import com.example.data.model.RequestStatus
import com.example.data.model.RequestUrgency

private enum class RequestScopeFilter(val label: String) {
    ALL_ACTIVE("All Active"),
    CRITICAL("Critical"),
    MY_REQUESTS("My Requests")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RequestsScreen(
    currentUserId: String,
    defaultUserName: String,
    donorProfile: DonorProfile?,
    activeRequestsState: UiState<List<BloodRequest>>,
    myRequestsState: UiState<List<BloodRequest>>,
    myPledgesState: UiState<List<DonationPledge>>,
    isSubmitting: Boolean,
    onPledgeToRequest: (BloodRequest, String, String) -> Unit,
    onRequireScreeningForPledge: () -> Unit,
    onUpdateRequestStatus: (String, RequestStatus) -> Unit,
    onCreateRequest: (
        requesterName: String,
        hospitalName: String,
        city: String,
        bloodType: BloodType,
        urgency: RequestUrgency,
        unitsNeeded: Int,
        notes: String,
        onDone: () -> Unit
    ) -> Unit
) {
    var selectedScope by rememberSaveable { mutableStateOf(RequestScopeFilter.ALL_ACTIVE) }
    var selectedBloodFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var citySearch by rememberSaveable { mutableStateOf("") }
    var showCreateDialog by rememberSaveable { mutableStateOf(false) }

    val pledgedRequestIds = remember(myPledgesState) {
        ((myPledgesState as? UiState.Success)?.data ?: emptyList())
            .map { it.requestId }
            .toSet()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .align(Alignment.TopCenter),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                OutlinedTextField(
                    value = citySearch,
                    onValueChange = { citySearch = it },
                    placeholder = { Text("Filter requests by city or hospital...") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("requests_city_search")
                )
            }

            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(RequestScopeFilter.entries) { scope ->
                        FilterChip(
                            selected = selectedScope == scope,
                            onClick = { selectedScope = scope },
                            label = { Text(scope.label) },
                            modifier = Modifier.testTag("request_scope_${scope.name}")
                        )
                    }
                }
            }

            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(
                            selected = selectedBloodFilter == null,
                            onClick = { selectedBloodFilter = null },
                            label = { Text("All Types") },
                            modifier = Modifier.testTag("request_blood_all")
                        )
                    }
                    items(BloodType.entries) { bt ->
                        FilterChip(
                            selected = selectedBloodFilter == bt.label,
                            onClick = {
                                selectedBloodFilter = if (selectedBloodFilter == bt.label) null else bt.label
                            },
                            label = { Text(bt.label, fontWeight = FontWeight.Bold) },
                            modifier = Modifier.testTag("request_blood_${bt.name}")
                        )
                    }
                }
            }

            val sourceState = if (selectedScope == RequestScopeFilter.MY_REQUESTS) {
                myRequestsState
            } else {
                activeRequestsState
            }

            when (sourceState) {
                is UiState.Loading -> item { StateLoadingCard("Streaming live blood requests...") }
                is UiState.Error -> item { StateErrorCard(sourceState.message) }
                is UiState.Success -> {
                    val filtered = sourceState.data.filter { req ->
                        val matchesScope = when (selectedScope) {
                            RequestScopeFilter.CRITICAL -> req.urgency == RequestUrgency.CRITICAL.name
                            else -> true
                        }
                        val matchesBlood = selectedBloodFilter == null || req.bloodType == selectedBloodFilter
                        val q = citySearch.trim().lowercase()
                        val matchesQuery = q.isEmpty() ||
                            req.city.lowercase().contains(q) ||
                            req.hospitalName.lowercase().contains(q)
                        matchesScope && matchesBlood && matchesQuery
                    }

                    if (filtered.isEmpty()) {
                        item {
                            EmptyStateCard(
                                title = "No matching blood requests",
                                subtitle = "Try clearing filters or broadcast a new urgent blood request."
                            )
                        }
                    } else {
                        items(filtered, key = { it.id }) { req ->
                            BloodRequestCard(
                                request = req,
                                isOwner = req.requesterId == currentUserId,
                                hasPledged = pledgedRequestIds.contains(req.id),
                                donorProfile = donorProfile,
                                isSubmitting = isSubmitting,
                                onPledge = {
                                    if (donorProfile?.screeningPassed == true) {
                                        onPledgeToRequest(
                                            req,
                                            donorProfile.fullName.ifBlank { defaultUserName },
                                            donorProfile.bloodType
                                        )
                                    } else {
                                        onRequireScreeningForPledge()
                                    }
                                },
                                onMarkFulfilled = { onUpdateRequestStatus(req.id, RequestStatus.FULFILLED) },
                                onCancelRequest = { onUpdateRequestStatus(req.id, RequestStatus.CANCELLED) }
                            )
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = { showCreateDialog = true },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
                .testTag("create_blood_request_fab")
        ) {
            Icon(Icons.Filled.Add, contentDescription = "Broadcast blood request")
        }
    }

    if (showCreateDialog) {
        CreateBloodRequestDialog(
            defaultRequesterName = donorProfile?.fullName?.ifBlank { defaultUserName } ?: defaultUserName,
            defaultCity = donorProfile?.city?.ifBlank { "San Francisco" } ?: "San Francisco",
            isSubmitting = isSubmitting,
            onDismiss = { showCreateDialog = false },
            onSubmit = { requesterName, hospitalName, city, bloodType, urgency, units, notes ->
                onCreateRequest(
                    requesterName,
                    hospitalName,
                    city,
                    bloodType,
                    urgency,
                    units,
                    notes
                ) {
                    showCreateDialog = false
                }
            }
        )
    }
}

@Composable
private fun BloodRequestCard(
    request: BloodRequest,
    isOwner: Boolean,
    hasPledged: Boolean,
    donorProfile: DonorProfile?,
    isSubmitting: Boolean,
    onPledge: () -> Unit,
    onMarkFulfilled: () -> Unit,
    onCancelRequest: () -> Unit
) {
    val urgency = RequestUrgency.fromRaw(request.urgency)
    val status = RequestStatus.fromRaw(request.status)
    val progress = if (request.unitsNeeded > 0) {
        (request.unitsFulfilled.toFloat() / request.unitsNeeded.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("blood_request_card_${request.id}")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    BloodTypeBadge(
                        bloodType = request.bloodType,
                        highlighted = urgency == RequestUrgency.CRITICAL
                    )
                    Column {
                        Text(
                            text = request.hospitalName,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.LocationCity,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = request.city,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
                UrgencyPill(urgency)
            }

            if (request.notes.isNotBlank()) {
                Text(
                    text = request.notes,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${request.unitsFulfilled} of ${request.unitsNeeded} units pledged (${request.pledgeCount} donors)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    StatusPill(status)
                }
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(999.dp)),
                    color = if (status == RequestStatus.FULFILLED) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
            }

            if (request.active) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (hasPledged) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Row(
                                modifier = Modifier.padding(vertical = 12.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Unit Pledged",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
                    } else if (request.unitsFulfilled < request.unitsNeeded) {
                        Button(
                            onClick = onPledge,
                            enabled = !isSubmitting,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("pledge_button_${request.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Favorite,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (donorProfile?.screeningPassed == true) {
                                    "Pledge 1 Unit"
                                } else {
                                    "Screen & Pledge"
                                }
                            )
                        }
                    }

                    if (isOwner) {
                        OutlinedButton(
                            onClick = onMarkFulfilled,
                            enabled = !isSubmitting,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("fulfill_request_${request.id}")
                        ) {
                            Text("Fulfilled")
                        }
                        OutlinedButton(
                            onClick = onCancelRequest,
                            enabled = !isSubmitting,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("cancel_request_${request.id}")
                        ) {
                            Text("Cancel")
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun CreateBloodRequestDialog(
    defaultRequesterName: String,
    defaultCity: String,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (
        requesterName: String,
        hospitalName: String,
        city: String,
        bloodType: BloodType,
        urgency: RequestUrgency,
        unitsNeeded: Int,
        notes: String
    ) -> Unit
) {
    var requesterName by rememberSaveable { mutableStateOf(defaultRequesterName) }
    var hospitalName by rememberSaveable { mutableStateOf("") }
    var city by rememberSaveable { mutableStateOf(defaultCity) }
    var selectedBloodType by rememberSaveable { mutableStateOf(BloodType.O_NEG.name) }
    var selectedUrgency by rememberSaveable { mutableStateOf(RequestUrgency.URGENT.name) }
    var unitsText by rememberSaveable { mutableStateOf("2") }
    var notes by rememberSaveable { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BackHandler(onBack = onDismiss)
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(stringResource(R.string.new_request_title)) },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Filled.Close, contentDescription = "Close")
                        }
                    }
                )
            }
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                OutlinedTextField(
                    value = hospitalName,
                    onValueChange = { hospitalName = it; errorMsg = null },
                    label = { Text("Hospital or Blood Bank Name") },
                    leadingIcon = { Icon(Icons.Filled.LocalHospital, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_request_hospital_input")
                )

                OutlinedTextField(
                    value = city,
                    onValueChange = { city = it; errorMsg = null },
                    label = { Text("Station City Name") },
                    leadingIcon = { Icon(Icons.Filled.LocationCity, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_request_city_input")
                )

                OutlinedTextField(
                    value = requesterName,
                    onValueChange = { requesterName = it },
                    label = { Text("Coordinator / Requester Name") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Blood Group Needed", style = MaterialTheme.typography.titleSmall)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BloodType.entries.forEach { bt ->
                        FilterChip(
                            selected = selectedBloodType == bt.name,
                            onClick = { selectedBloodType = bt.name },
                            label = { Text(bt.label, fontWeight = FontWeight.Bold) }
                        )
                    }
                }

                Text("Urgency Tier", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RequestUrgency.entries.forEach { urg ->
                        FilterChip(
                            selected = selectedUrgency == urg.name,
                            onClick = { selectedUrgency = urg.name },
                            label = { Text(urg.label) },
                            modifier = Modifier.testTag("create_request_urgency_${urg.name}")
                        )
                    }
                }

                if (selectedUrgency == RequestUrgency.CRITICAL.name) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("critical_sms_notice_card")
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Sms,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Critical City SMS Dispatch: Verified donors in ${city.trim().ifBlank { "this city" }} with SMS alerts enabled will automatically receive an automated Twilio SMS alert.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = unitsText,
                    onValueChange = { unitsText = it.filter { c -> c.isDigit() }.take(2); errorMsg = null },
                    label = { Text("Units Needed (1–20)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_request_units_input")
                )

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it.take(240) },
                    label = { Text("Clinical / Ward Notes (Optional)") },
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                if (errorMsg != null) {
                    StateErrorCard(errorMsg.orEmpty())
                }

                Button(
                    onClick = {
                        val units = unitsText.toIntOrNull()
                        when {
                            hospitalName.trim().length < 2 -> errorMsg = "Enter a valid hospital name."
                            city.trim().length < 2 -> errorMsg = "Enter the city name."
                            units == null || units !in 1..20 -> errorMsg = "Units needed must be 1 to 20."
                            else -> onSubmit(
                                requesterName,
                                hospitalName,
                                city,
                                BloodType.valueOf(selectedBloodType),
                                RequestUrgency.valueOf(selectedUrgency),
                                units,
                                notes
                            )
                        }
                    },
                    enabled = !isSubmitting,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("submit_blood_request_button")
                ) {
                    Text("Publish Real-Time Request")
                }
            }
        }
    }
}
