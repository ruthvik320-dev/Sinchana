package com.example.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.LocationCity
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.BloodRequest
import com.example.data.model.DonationStation
import com.example.data.model.DonorProfile
import com.example.data.model.RequestUrgency

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OverviewScreen(
    userDisplayName: String,
    donorProfileState: UiState<DonorProfile?>,
    activeRequestsState: UiState<List<BloodRequest>>,
    stationsState: UiState<List<DonationStation>>,
    onStartScreeningQuiz: () -> Unit,
    onToggleAvailability: (Boolean) -> Unit,
    onNavigateToRequests: () -> Unit,
    onNavigateToCenters: () -> Unit,
    onNavigateToDonor: () -> Unit
) {
    val activeRequests = (activeRequestsState as? UiState.Success)?.data.orEmpty()
    val stations = (stationsState as? UiState.Success)?.data.orEmpty()
    val totalUnitsAvailable = stations.sumOf { it.totalUnits() }
    val stationCities = stations.map { it.city }.distinct().sorted()

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Hero Editorial Card
            item {
                Card(
                    shape = RoundedCornerShape(26.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        Image(
                            painter = painterResource(id = R.drawable.img_hero_blood_drive),
                            contentDescription = "PulseLink blood donation station illustration",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(156.dp)
                                .clip(RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp))
                        )
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Welcome, ${userDisplayName.ifBlank { "Donor" }}",
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OverviewMetricTile(
                                    label = "Live Requests",
                                    value = activeRequests.size.toString(),
                                    modifier = Modifier.weight(1f),
                                    onClick = onNavigateToRequests
                                )
                                OverviewMetricTile(
                                    label = "Station Cities",
                                    value = stationCities.size.toString(),
                                    modifier = Modifier.weight(1f),
                                    onClick = onNavigateToCenters
                                )
                                OverviewMetricTile(
                                    label = "Units Ready",
                                    value = totalUnitsAvailable.toString(),
                                    modifier = Modifier.weight(1f),
                                    onClick = onNavigateToCenters
                                )
                            }
                        }
                    }
                }
            }

            // Donor Eligibility & Registration Gate Summary
            item {
                when (donorProfileState) {
                    is UiState.Loading -> StateLoadingCard("Checking donor verification...")
                    is UiState.Error -> StateErrorCard(donorProfileState.message)
                    is UiState.Success -> {
                        val profile = donorProfileState.data
                        if (profile == null) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                                shape = RoundedCornerShape(22.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(18.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.HealthAndSafety,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = "Donor Pre-Screening Required",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    }
                                    Text(
                                        text = "Pass the 5-question health quiz (weight, age, travel, medical history) to unlock your verified donor profile.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    Button(
                                        onClick = onStartScreeningQuiz,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("overview_start_screening_button")
                                    ) {
                                        Text("Take Pre-Screening Quiz")
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        } else {
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(22.dp),
                                tonalElevation = 2.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(22.dp))
                                    .clickable(onClick = onNavigateToDonor)
                            ) {
                                Row(
                                    modifier = Modifier.padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    BloodTypeBadge(bloodType = profile.bloodType, highlighted = true)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.CheckCircle,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.secondary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = "Verified Donor • ${profile.city}",
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                        Text(
                                            text = if (profile.availableToDonate) {
                                                "Active for hospital requests"
                                            } else {
                                                "Availability paused"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Switch(
                                        checked = profile.availableToDonate,
                                        onCheckedChange = onToggleAvailability
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Blood Available Station Cities
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Blood Available Station Cities",
                        style = MaterialTheme.typography.titleLarge
                    )
                    TextButton(onClick = onNavigateToCenters) {
                        Text("Map View")
                    }
                }
                if (stationCities.isEmpty()) {
                    StateLoadingCard("Loading station cities...")
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        stationCities.forEach { city ->
                            val cityUnits = stations
                                .filter { it.city == city }
                                .sumOf { it.totalUnits() }
                            Surface(
                                onClick = onNavigateToCenters,
                                color = MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(14.dp),
                                tonalElevation = 1.dp
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.LocationCity,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "$city • ${cityUnits}u",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Urgent Live Blood Requests Preview
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Urgent Live Requests",
                        style = MaterialTheme.typography.titleLarge
                    )
                    TextButton(onClick = onNavigateToRequests) {
                        Text("Track All")
                    }
                }
            }

            when (activeRequestsState) {
                is UiState.Loading -> item { StateLoadingCard("Loading live requests...") }
                is UiState.Error -> item { StateErrorCard(activeRequestsState.message) }
                is UiState.Success -> {
                    val topRequests = activeRequestsState.data.take(3)
                    if (topRequests.isEmpty()) {
                        item {
                            EmptyStateCard(
                                title = "No active blood requests",
                                subtitle = "All community blood requests are currently fulfilled.",
                                icon = Icons.Filled.MonitorHeart
                            )
                        }
                    } else {
                        items(topRequests, key = { it.id }) { req ->
                            Surface(
                                onClick = onNavigateToRequests,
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
                                    BloodTypeBadge(
                                        bloodType = req.bloodType,
                                        highlighted = req.urgency == RequestUrgency.CRITICAL.name
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = req.hospitalName,
                                            style = MaterialTheme.typography.titleSmall
                                        )
                                        Text(
                                            text = "${req.city} • ${req.unitsFulfilled}/${req.unitsNeeded} units pledged",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    UrgencyPill(RequestUrgency.fromRaw(req.urgency))
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun OverviewMetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
