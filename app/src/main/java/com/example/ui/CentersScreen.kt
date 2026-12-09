package com.example.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.LocationCity
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.model.BloodType
import com.example.data.model.DonationStation
import com.google.android.gms.location.LocationServices
import kotlin.math.hypot

@Composable
fun CentersScreen(
    stationsState: UiState<List<DonationStation>>,
    deviceCoordinates: DeviceCoordinates?,
    isSubmitting: Boolean,
    onDeviceLocationUpdated: (Double, Double) -> Unit,
    onCreateStation: (
        name: String,
        city: String,
        address: String,
        latitude: Double,
        longitude: Double,
        hours: String,
        contactLabel: String,
        unitsByType: Map<BloodType, Int>,
        onDone: () -> Unit
    ) -> Unit
) {
    val context = LocalContext.current
    var cityQuery by rememberSaveable { mutableStateOf("") }
    var selectedCityChip by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedBloodFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedStationId by rememberSaveable { mutableStateOf<String?>(null) }
    var showAddStationDialog by rememberSaveable { mutableStateOf(false) }

    val fetchCoarseLocation = remember(context) {
        {
            val hasPermission = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
            if (hasPermission) {
                LocationServices.getFusedLocationProviderClient(context)
                    .lastLocation
                    .addOnSuccessListener { loc ->
                        if (loc != null) {
                            onDeviceLocationUpdated(loc.latitude, loc.longitude)
                        }
                    }
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) fetchCoarseLocation()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 660.dp)
                .align(Alignment.TopCenter),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = cityQuery,
                        onValueChange = { cityQuery = it },
                        placeholder = { Text("Search station city name or center...") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("station_city_search")
                    )
                    Surface(
                        onClick = {
                            val granted = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.ACCESS_COARSE_LOCATION
                            ) == PackageManager.PERMISSION_GRANTED
                            if (granted) {
                                fetchCoarseLocation()
                            } else {
                                permissionLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                            }
                        },
                        color = if (deviceCoordinates != null) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.primaryContainer
                        },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .size(54.dp)
                            .testTag("locate_stations_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.MyLocation,
                                contentDescription = "Sort stations near my location",
                                tint = if (deviceCoordinates != null) {
                                    MaterialTheme.colorScheme.secondary
                                } else {
                                    MaterialTheme.colorScheme.primary
                                }
                            )
                        }
                    }
                }
            }

            when (stationsState) {
                is UiState.Loading -> item { StateLoadingCard("Mapping blood donation stations...") }
                is UiState.Error -> item { StateErrorCard(stationsState.message) }
                is UiState.Success -> {
                    val allStations = stationsState.data
                    val distinctCities = allStations.map { it.city }.distinct().sorted()

                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item {
                                FilterChip(
                                    selected = selectedCityChip == null,
                                    onClick = { selectedCityChip = null },
                                    label = { Text("All Cities (${distinctCities.size})") },
                                    modifier = Modifier.testTag("city_filter_all")
                                )
                            }
                            items(distinctCities) { cityName ->
                                FilterChip(
                                    selected = selectedCityChip == cityName,
                                    onClick = {
                                        selectedCityChip = if (selectedCityChip == cityName) null else cityName
                                    },
                                    label = { Text(cityName) },
                                    modifier = Modifier.testTag("city_filter_$cityName")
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
                                    label = { Text("Any Blood Stock") }
                                )
                            }
                            items(BloodType.entries) { bt ->
                                FilterChip(
                                    selected = selectedBloodFilter == bt.label,
                                    onClick = {
                                        selectedBloodFilter = if (selectedBloodFilter == bt.label) null else bt.label
                                    },
                                    label = { Text("${bt.label} Ready", fontWeight = FontWeight.Bold) }
                                )
                            }
                        }
                    }

                    val filteredStations = allStations
                        .filter { station ->
                            val matchesChip = selectedCityChip == null || station.city.equals(selectedCityChip, ignoreCase = true)
                            val q = cityQuery.trim().lowercase()
                            val matchesSearch = q.isEmpty() ||
                                station.city.lowercase().contains(q) ||
                                station.name.lowercase().contains(q) ||
                                station.address.lowercase().contains(q)
                            val matchesBlood = selectedBloodFilter == null ||
                                station.unitsFor(selectedBloodFilter!!) > 0L
                            matchesChip && matchesSearch && matchesBlood
                        }
                        .let { list ->
                            if (deviceCoordinates != null) {
                                list.sortedBy {
                                    haversineKm(
                                        deviceCoordinates.latitude,
                                        deviceCoordinates.longitude,
                                        it.latitude,
                                        it.longitude
                                    )
                                }
                            } else {
                                list
                            }
                        }

                    val activeStation = filteredStations.firstOrNull { it.id == selectedStationId }
                        ?: filteredStations.firstOrNull()

                    if (filteredStations.isNotEmpty()) {
                        item {
                            StationLocationMapCard(
                                stations = filteredStations,
                                selectedStation = activeStation,
                                deviceCoordinates = deviceCoordinates,
                                onSelectStation = { station -> selectedStationId = station.id }
                            )
                        }
                    }

                    if (filteredStations.isEmpty()) {
                        item {
                            EmptyStateCard(
                                title = "No blood stations found",
                                subtitle = "Try another city name or add a new local blood donation station.",
                                icon = Icons.Filled.LocationCity
                            )
                        }
                    } else {
                        items(filteredStations, key = { it.id }) { station ->
                            val distanceKm = deviceCoordinates?.let {
                                haversineKm(it.latitude, it.longitude, station.latitude, station.longitude)
                            }
                            StationDetailCard(
                                station = station,
                                isSelected = activeStation?.id == station.id,
                                distanceKm = distanceKm,
                                highlightedBloodType = selectedBloodFilter,
                                onSelect = { selectedStationId = station.id },
                                onOpenMaps = {
                                    val uri = Uri.parse(
                                        "geo:${station.latitude},${station.longitude}?q=${Uri.encode("${station.name}, ${station.city}")}"
                                    )
                                    val mapIntent = Intent(Intent.ACTION_VIEW, uri)
                                    runCatching { context.startActivity(mapIntent) }
                                }
                            )
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = { showAddStationDialog = true },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
                .testTag("add_station_fab")
        ) {
            Icon(Icons.Filled.AddLocationAlt, contentDescription = "Add donation station")
        }
    }

    if (showAddStationDialog) {
        AddStationDialog(
            isSubmitting = isSubmitting,
            onDismiss = { showAddStationDialog = false },
            onSubmit = { name, city, address, lat, lon, hours, contact, stock ->
                onCreateStation(name, city, address, lat, lon, hours, contact, stock) {
                    showAddStationDialog = false
                }
            }
        )
    }
}

@Composable
private fun StationLocationMapCard(
    stations: List<DonationStation>,
    selectedStation: DonationStation?,
    deviceCoordinates: DeviceCoordinates?,
    onSelectStation: (DonationStation) -> Unit
) {
    val textMeasurer: TextMeasurer = rememberTextMeasurer()
    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val surfaceColor = MaterialTheme.colorScheme.surface
    val mapBg = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
    val labelColor = MaterialTheme.colorScheme.onSurface

    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Station Location Map",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "Tap any city pin to inspect live blood units",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Text(
                        text = "${stations.size} Stations",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            // Compute coordinate bounding box from stations + optional device coordinates
            val allLats = stations.map { it.latitude } + listOfNotNull(deviceCoordinates?.latitude)
            val allLons = stations.map { it.longitude } + listOfNotNull(deviceCoordinates?.longitude)
            val minLat = (allLats.minOrNull() ?: 30.0) - 1.5
            val maxLat = (allLats.maxOrNull() ?: 48.0) + 1.5
            val minLon = (allLons.minOrNull() ?: -123.0) - 2.5
            val maxLon = (allLons.maxOrNull() ?: -71.0) + 2.5
            val latSpan = (maxLat - minLat).coerceAtLeast(0.5)
            val lonSpan = (maxLon - minLon).coerceAtLeast(0.5)

            var pinCenters by remember { mutableStateOf<List<Pair<DonationStation, Offset>>>(emptyList()) }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(mapBg)
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(stations) {
                            detectTapGestures { tapOffset ->
                                val nearest = pinCenters.minByOrNull { (_, pos) ->
                                    hypot((tapOffset.x - pos.x).toDouble(), (tapOffset.y - pos.y).toDouble())
                                }
                                if (nearest != null) {
                                    val dist = hypot(
                                        (tapOffset.x - nearest.second.x).toDouble(),
                                        (tapOffset.y - nearest.second.y).toDouble()
                                    )
                                    if (dist <= 72.0) {
                                        onSelectStation(nearest.first)
                                    }
                                }
                            }
                        }
                ) {
                    val padX = size.width * 0.11f
                    val padY = size.height * 0.16f
                    val drawW = size.width - padX * 2
                    val drawH = size.height - padY * 2

                    // Cartographic coordinate grid
                    for (i in 1..4) {
                        val y = size.height * (i / 5f)
                        drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
                    }
                    for (i in 1..5) {
                        val x = size.width * (i / 6f)
                        drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1.dp.toPx())
                    }

                    // Route corridor connecting stations lightly
                    val computedPins = stations.map { station ->
                        val normX = ((station.longitude - minLon) / lonSpan).toFloat().coerceIn(0f, 1f)
                        val normY = (1.0 - (station.latitude - minLat) / latSpan).toFloat().coerceIn(0f, 1f)
                        station to Offset(padX + normX * drawW, padY + normY * drawH)
                    }
                    pinCenters = computedPins

                    if (computedPins.size >= 2) {
                        val corridor = Path().apply {
                            moveTo(computedPins.first().second.x, computedPins.first().second.y)
                            computedPins.drop(1).forEach { (_, pt) -> lineTo(pt.x, pt.y) }
                        }
                        drawPath(
                            path = corridor,
                            color = primaryColor.copy(alpha = 0.22f),
                            style = Stroke(width = 2.dp.toPx())
                        )
                    }

                    // Optional user device pin
                    deviceCoordinates?.let { dev ->
                        val ux = padX + (((dev.longitude - minLon) / lonSpan).toFloat().coerceIn(0f, 1f)) * drawW
                        val uy = padY + ((1.0 - (dev.latitude - minLat) / latSpan).toFloat().coerceIn(0f, 1f)) * drawH
                        drawCircle(
                            color = secondaryColor.copy(alpha = 0.25f),
                            radius = 16.dp.toPx(),
                            center = Offset(ux, uy)
                        )
                        drawCircle(
                            color = secondaryColor,
                            radius = 6.dp.toPx(),
                            center = Offset(ux, uy)
                        )
                    }

                    // Station pins + City Name tags
                    computedPins.forEach { (station, center) ->
                        val isSelected = station.id == selectedStation?.id
                        if (isSelected) {
                            drawCircle(
                                color = primaryColor.copy(alpha = 0.20f),
                                radius = 20.dp.toPx(),
                                center = center
                            )
                        }
                        drawCircle(
                            color = surfaceColor,
                            radius = if (isSelected) 11.dp.toPx() else 8.dp.toPx(),
                            center = center
                        )
                        drawCircle(
                            color = if (isSelected) primaryColor else primaryColor.copy(alpha = 0.78f),
                            radius = if (isSelected) 8.dp.toPx() else 5.5.dp.toPx(),
                            center = center
                        )

                        val measured = textMeasurer.measure(
                            text = station.city,
                            style = TextStyle(
                                fontSize = if (isSelected) 11.sp else 10.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = labelColor
                            )
                        )
                        val textX = (center.x - measured.size.width / 2f)
                            .coerceIn(6f, size.width - measured.size.width - 6f)
                        val textY = (center.y + 11.dp.toPx())
                            .coerceAtMost(size.height - measured.size.height - 4f)
                        drawText(
                            textLayoutResult = measured,
                            topLeft = Offset(textX, textY)
                        )
                    }
                }
            }

            if (selectedStation != null) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${selectedStation.city} • ${selectedStation.name}",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "${selectedStation.totalUnits()} total units ready • ${selectedStation.availableBloodTypes.joinToString(", ")}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StationDetailCard(
    station: DonationStation,
    isSelected: Boolean,
    distanceKm: Double?,
    highlightedBloodType: String?,
    onSelect: () -> Unit,
    onOpenMaps: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isSelected) 3.dp else 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onSelect)
            .testTag("station_card_${station.id}")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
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
                                text = station.city,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = station.name,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = station.address,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (distanceKm != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            text = "${"%.1f".format(distanceKm)} km",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Schedule,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = station.hours,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = station.contactLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Medium
                )
            }

            Text(
                text = "Available Blood Inventory (${station.city})",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BloodType.entries.forEach { bt ->
                    val units = station.unitsFor(bt.label)
                    val isMatched = highlightedBloodType == bt.label
                    Surface(
                        color = when {
                            isMatched -> MaterialTheme.colorScheme.primary
                            units > 0 -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                            else -> MaterialTheme.colorScheme.surfaceVariant
                        },
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            text = "${bt.label}: ${units}u",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = when {
                                isMatched -> MaterialTheme.colorScheme.onPrimary
                                units > 0 -> MaterialTheme.colorScheme.onSecondaryContainer
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            OutlinedButton(
                onClick = onOpenMaps,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("open_maps_${station.id}")
            ) {
                Icon(
                    imageVector = Icons.Filled.Directions,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Map Directions to ${station.city} Center")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddStationDialog(
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (
        name: String,
        city: String,
        address: String,
        latitude: Double,
        longitude: Double,
        hours: String,
        contactLabel: String,
        unitsByType: Map<BloodType, Int>
    ) -> Unit
) {
    var name by rememberSaveable { mutableStateOf("") }
    var city by rememberSaveable { mutableStateOf("") }
    var address by rememberSaveable { mutableStateOf("") }
    var latText by rememberSaveable { mutableStateOf("34.0522") }
    var lonText by rememberSaveable { mutableStateOf("-118.2437") }
    var hours by rememberSaveable { mutableStateOf("08:00 AM – 07:00 PM") }
    var contact by rememberSaveable { mutableStateOf("(800) 555-0199") }
    var oPlusUnits by rememberSaveable { mutableStateOf("12") }
    var oNegUnits by rememberSaveable { mutableStateOf("5") }
    var aPlusUnits by rememberSaveable { mutableStateOf("10") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BackHandler(onBack = onDismiss)
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(stringResource(R.string.add_station_title)) },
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
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; errorMsg = null },
                    label = { Text("Donation Center Name") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_station_name_input")
                )
                OutlinedTextField(
                    value = city,
                    onValueChange = { city = it; errorMsg = null },
                    label = { Text("Blood Available Station City Name") },
                    leadingIcon = { Icon(Icons.Filled.LocationCity, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_station_city_input")
                )
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it; errorMsg = null },
                    label = { Text("Street Address") },
                    leadingIcon = { Icon(Icons.Filled.LocationOn, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_station_address_input")
                )

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = latText,
                        onValueChange = { latText = it; errorMsg = null },
                        label = { Text("Latitude") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = lonText,
                        onValueChange = { lonText = it; errorMsg = null },
                        label = { Text("Longitude") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = hours,
                    onValueChange = { hours = it },
                    label = { Text("Operating Hours") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = contact,
                    onValueChange = { contact = it },
                    label = { Text("Station Desk Phone") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Initial Blood Units Available", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = oPlusUnits,
                        onValueChange = { oPlusUnits = it.filter { c -> c.isDigit() }.take(3) },
                        label = { Text("O+ Units") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = oNegUnits,
                        onValueChange = { oNegUnits = it.filter { c -> c.isDigit() }.take(3) },
                        label = { Text("O- Units") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = aPlusUnits,
                        onValueChange = { aPlusUnits = it.filter { c -> c.isDigit() }.take(3) },
                        label = { Text("A+ Units") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    )
                }

                if (errorMsg != null) {
                    StateErrorCard(errorMsg.orEmpty())
                }

                Button(
                    onClick = {
                        val lat = latText.toDoubleOrNull()
                        val lon = lonText.toDoubleOrNull()
                        when {
                            name.trim().length < 2 -> errorMsg = "Enter a valid station name."
                            city.trim().length < 2 -> errorMsg = "Enter the station city name."
                            address.trim().length < 4 -> errorMsg = "Enter a valid street address."
                            lat == null || lat !in -90.0..90.0 -> errorMsg = "Latitude must be -90 to 90."
                            lon == null || lon !in -180.0..180.0 -> errorMsg = "Longitude must be -180 to 180."
                            else -> {
                                val stock = mapOf(
                                    BloodType.O_POS to (oPlusUnits.toIntOrNull() ?: 0),
                                    BloodType.O_NEG to (oNegUnits.toIntOrNull() ?: 0),
                                    BloodType.A_POS to (aPlusUnits.toIntOrNull() ?: 0),
                                    BloodType.A_NEG to 2,
                                    BloodType.B_POS to 4,
                                    BloodType.B_NEG to 1,
                                    BloodType.AB_POS to 2,
                                    BloodType.AB_NEG to 1
                                )
                                onSubmit(name, city, address, lat, lon, hours, contact, stock)
                            }
                        }
                    },
                    enabled = !isSubmitting,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("submit_station_button")
                ) {
                    Text("Save Donation Station")
                }
            }
        }
    }
}
