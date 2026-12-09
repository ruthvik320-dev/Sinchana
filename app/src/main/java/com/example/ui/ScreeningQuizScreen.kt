package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FlightTakeoff
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.MedicalInformation
import androidx.compose.material.icons.filled.MonitorWeight
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.ScreeningEvaluation
import com.example.data.model.ScreeningQuizAnswers

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ScreeningQuizScreen(
    isSubmitting: Boolean,
    evaluationResult: ScreeningEvaluation?,
    onSubmitQuiz: (ScreeningQuizAnswers) -> Unit,
    onRetakeQuiz: () -> Unit,
    onProceedToProfile: (ageYears: Int, weightKg: Int) -> Unit,
    onBack: () -> Unit
) {
    var stepIndex by rememberSaveable { mutableIntStateOf(0) }
    var weightText by rememberSaveable { mutableStateOf("65") }
    var ageText by rememberSaveable { mutableStateOf("26") }
    var recentTravelRisk by rememberSaveable { mutableStateOf<Boolean?>(null) }
    var medicalConditionRisk by rememberSaveable { mutableStateOf<Boolean?>(null) }
    var recentDonationWithin56Days by rememberSaveable { mutableStateOf<Boolean?>(null) }
    var inputError by rememberSaveable { mutableStateOf<String?>(null) }

    BackHandler {
        if (evaluationResult == null && stepIndex > 0) {
            stepIndex -= 1
        } else {
            onBack()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.screening_title),
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            if (evaluationResult == null && stepIndex > 0) {
                                stepIndex -= 1
                            } else {
                                onBack()
                            }
                        },
                        modifier = Modifier.testTag("screening_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Navigate back"
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (evaluationResult != null) {
                    ScreeningResultCard(
                        evaluation = evaluationResult,
                        onProceedToProfile = {
                            onProceedToProfile(
                                evaluationResult.answers.ageYears,
                                evaluationResult.answers.weightKg
                            )
                        },
                        onRetake = {
                            stepIndex = 0
                            recentTravelRisk = null
                            medicalConditionRisk = null
                            recentDonationWithin56Days = null
                            inputError = null
                            onRetakeQuiz()
                        },
                        onBack = onBack
                    )
                } else {
                    // Progress header
                    val totalSteps = 5
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Question ${stepIndex + 1} of $totalSteps",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "${((stepIndex + 1) * 100) / totalSteps}%",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    LinearProgressIndicator(
                        progress = { (stepIndex + 1).toFloat() / totalSteps.toFloat() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(999.dp)),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.primaryContainer
                    )

                    if (stepIndex == 0) {
                        Image(
                            painter = painterResource(id = R.drawable.img_donor_screening),
                            contentDescription = "Health screening clipboard illustration",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(150.dp)
                                .clip(RoundedCornerShape(22.dp))
                        )
                    }

                    AnimatedContent(
                        targetState = stepIndex,
                        label = "screening_step"
                    ) { currentStep ->
                        when (currentStep) {
                            0 -> NumericQuestionCard(
                                icon = Icons.Filled.MonitorWeight,
                                category = "Weight Eligibility",
                                question = "What is your current body weight (in kg)?",
                                guidance = "Standard donor safety guidelines require a minimum weight of 50 kg (110 lbs) to safely donate one whole blood unit.",
                                label = "Weight (kg)",
                                value = weightText,
                                onValueChange = {
                                    weightText = it.filter { ch -> ch.isDigit() }.take(3)
                                    inputError = null
                                },
                                quickChoices = listOf("45" to "< 50 kg", "55" to "55 kg", "68" to "68 kg", "82" to "82 kg"),
                                testTagPrefix = "weight"
                            )

                            1 -> NumericQuestionCard(
                                icon = Icons.Filled.HealthAndSafety,
                                category = "Age Eligibility",
                                question = "How old are you today (in years)?",
                                guidance = "Registered whole-blood donors must be between 18 and 65 years old.",
                                label = "Age (years)",
                                value = ageText,
                                onValueChange = {
                                    ageText = it.filter { ch -> ch.isDigit() }.take(3)
                                    inputError = null
                                },
                                quickChoices = listOf("17" to "Under 18", "22" to "22 yrs", "34" to "34 yrs", "52" to "52 yrs"),
                                testTagPrefix = "age"
                            )

                            2 -> BooleanQuestionCard(
                                icon = Icons.Filled.FlightTakeoff,
                                category = "Recent Travel",
                                question = "Have you traveled to a malaria-endemic or restricted deferral region in the past 3 months?",
                                guidance = "International travel to certain tropical or high-risk zones carries a temporary 3-month precautionary deferral.",
                                yesLabel = "Yes, I traveled to a risk region",
                                noLabel = "No, no high-risk travel",
                                selectedValue = recentTravelRisk,
                                onSelect = {
                                    recentTravelRisk = it
                                    inputError = null
                                },
                                testTagPrefix = "travel"
                            )

                            3 -> BooleanQuestionCard(
                                icon = Icons.Filled.MedicalInformation,
                                category = "Medical History",
                                question = "Do you have a fever, active infection, major surgery within 6 months, or any blood-borne condition?",
                                guidance = "Donors must be feeling healthy and well on the day of donation, free of recent acute illness or surgical recovery.",
                                yesLabel = "Yes, I have one of these conditions",
                                noLabel = "No, I am healthy & cleared",
                                selectedValue = medicalConditionRisk,
                                onSelect = {
                                    medicalConditionRisk = it
                                    inputError = null
                                },
                                testTagPrefix = "medical"
                            )

                            else -> BooleanQuestionCard(
                                icon = Icons.Filled.Schedule,
                                category = "Donation Interval",
                                question = "Have you donated whole blood within the past 56 days (8 weeks)?",
                                guidance = "A 56-day recovery window ensures your red blood cell and iron levels replenish completely.",
                                yesLabel = "Yes, within the last 56 days",
                                noLabel = "No, 56+ days ago or first time",
                                selectedValue = recentDonationWithin56Days,
                                onSelect = {
                                    recentDonationWithin56Days = it
                                    inputError = null
                                },
                                testTagPrefix = "interval"
                            )
                        }
                    }

                    if (inputError != null) {
                        StateErrorCard(message = inputError.orEmpty())
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (stepIndex > 0) {
                            OutlinedButton(
                                onClick = {
                                    inputError = null
                                    stepIndex -= 1
                                },
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp)
                                    .testTag("screening_prev_button")
                            ) {
                                Text("Previous")
                            }
                        }

                        Button(
                            onClick = {
                                when (stepIndex) {
                                    0 -> {
                                        val w = weightText.toIntOrNull()
                                        if (w == null || w !in 10..300) {
                                            inputError = "Please enter a valid weight between 10 and 300 kg."
                                        } else {
                                            stepIndex = 1
                                        }
                                    }

                                    1 -> {
                                        val a = ageText.toIntOrNull()
                                        if (a == null || a !in 1..120) {
                                            inputError = "Please enter a valid age between 1 and 120."
                                        } else {
                                            stepIndex = 2
                                        }
                                    }

                                    2 -> {
                                        if (recentTravelRisk == null) {
                                            inputError = "Please select Yes or No for recent travel."
                                        } else {
                                            stepIndex = 3
                                        }
                                    }

                                    3 -> {
                                        if (medicalConditionRisk == null) {
                                            inputError = "Please select Yes or No for medical history."
                                        } else {
                                            stepIndex = 4
                                        }
                                    }

                                    4 -> {
                                        if (recentDonationWithin56Days == null) {
                                            inputError = "Please select Yes or No for recent donation interval."
                                        } else {
                                            val w = weightText.toIntOrNull() ?: 0
                                            val a = ageText.toIntOrNull() ?: 0
                                            onSubmitQuiz(
                                                ScreeningQuizAnswers(
                                                    ageYears = a,
                                                    weightKg = w,
                                                    recentTravelRisk = recentTravelRisk == true,
                                                    medicalConditionRisk = medicalConditionRisk == true,
                                                    recentDonationWithin56Days = recentDonationWithin56Days == true
                                                )
                                            )
                                        }
                                    }
                                }
                            },
                            enabled = !isSubmitting,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .weight(1.4f)
                                .height(52.dp)
                                .testTag(if (stepIndex == 4) "screening_submit_button" else "screening_next_button")
                        ) {
                            if (isSubmitting) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            } else {
                                Text(if (stepIndex == 4) "Verify Eligibility" else "Continue")
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NumericQuestionCard(
    icon: ImageVector,
    category: String,
    question: String,
    guidance: String,
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    quickChoices: List<Pair<String, String>>,
    testTagPrefix: String
) {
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
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                }
                Text(
                    text = category.uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
            }

            Text(
                text = question,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = guidance,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                label = { Text(label) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("${testTagPrefix}_input")
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                quickChoices.forEach { (presetValue, chipLabel) ->
                    FilterChip(
                        selected = value == presetValue,
                        onClick = { onValueChange(presetValue) },
                        label = { Text(chipLabel) },
                        modifier = Modifier.testTag("${testTagPrefix}_preset_$presetValue")
                    )
                }
            }
        }
    }
}

@Composable
private fun BooleanQuestionCard(
    icon: ImageVector,
    category: String,
    question: String,
    guidance: String,
    yesLabel: String,
    noLabel: String,
    selectedValue: Boolean?,
    onSelect: (Boolean) -> Unit,
    testTagPrefix: String
) {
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
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                }
                Text(
                    text = category.uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
            }

            Text(
                text = question,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = guidance,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            AnswerOptionTile(
                title = noLabel,
                selected = selectedValue == false,
                onClick = { onSelect(false) },
                testTag = "${testTagPrefix}_no_option"
            )
            AnswerOptionTile(
                title = yesLabel,
                selected = selectedValue == true,
                onClick = { onSelect(true) },
                testTag = "${testTagPrefix}_yes_option"
            )
        }
    }
}

@Composable
private fun AnswerOptionTile(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            if (selected) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = "Selected",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun ScreeningResultCard(
    evaluation: ScreeningEvaluation,
    onProceedToProfile: () -> Unit,
    onRetake: () -> Unit,
    onBack: () -> Unit
) {
    val containerColor = if (evaluation.eligible) {
        MaterialTheme.colorScheme.secondaryContainer
    } else {
        MaterialTheme.colorScheme.errorContainer
    }
    val contentColor = if (evaluation.eligible) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onErrorContainer
    }

    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Surface(
                color = containerColor,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = if (evaluation.eligible) Icons.Filled.CheckCircle else Icons.Filled.WarningAmber,
                        contentDescription = null,
                        tint = contentColor,
                        modifier = Modifier.size(32.dp)
                    )
                    Column {
                        Text(
                            text = if (evaluation.eligible) "Pre-Screening Passed" else "Temporary Deferral",
                            style = MaterialTheme.typography.titleLarge,
                            color = contentColor
                        )
                        Text(
                            text = if (evaluation.eligible) {
                                "You meet all clinical criteria to complete your donor profile."
                            } else {
                                "Donor registration is locked until all eligibility criteria pass."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = contentColor
                        )
                    }
                }
            }

            if (evaluation.failedReasons.isNotEmpty()) {
                Text(
                    text = "Reasons requiring deferral",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.error
                )
                evaluation.failedReasons.forEach { reason ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Filled.WarningAmber,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = reason,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            if (evaluation.passedCriteria.isNotEmpty()) {
                Text(
                    text = "Cleared checks",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.secondary
                )
                evaluation.passedCriteria.forEach { item ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = item,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            if (evaluation.eligible) {
                Button(
                    onClick = onProceedToProfile,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("proceed_to_donor_profile_button")
                ) {
                    Text("Complete Donor Profile")
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = onBack,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("deferral_back_button")
                    ) {
                        Text("Close")
                    }
                    Button(
                        onClick = onRetake,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("retake_screening_button")
                    ) {
                        Text("Retake Quiz")
                    }
                }
            }
        }
    }
}
