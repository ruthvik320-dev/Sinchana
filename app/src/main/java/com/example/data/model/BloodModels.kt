package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class BloodType(val label: String) {
    O_POS("O+"),
    O_NEG("O-"),
    A_POS("A+"),
    A_NEG("A-"),
    B_POS("B+"),
    B_NEG("B-"),
    AB_POS("AB+"),
    AB_NEG("AB-");

    companion object {
        fun fromLabel(raw: String?): BloodType =
            entries.firstOrNull { it.label.equals(raw?.trim(), ignoreCase = true) } ?: O_POS
    }
}

enum class RequestUrgency(val label: String) {
    CRITICAL("Critical"),
    URGENT("Urgent"),
    STANDARD("Standard");

    companion object {
        fun fromRaw(raw: String?): RequestUrgency =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: STANDARD
    }
}

enum class RequestStatus(val label: String) {
    OPEN("Open"),
    IN_PROGRESS("In Progress"),
    FULFILLED("Fulfilled"),
    CANCELLED("Cancelled");

    companion object {
        fun fromRaw(raw: String?): RequestStatus =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: OPEN
    }
}

@Keep
@IgnoreExtraProperties
data class DonorProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val fullName: String = "",
    val bloodType: String = "O+",
    val city: String = "",
    val phone: String = "",
    val age: Long = 18L,
    val weightKg: Long = 50L,
    val screeningPassed: Boolean = false,
    val availableToDonate: Boolean = true,
    val smsAlertsEnabled: Boolean = true,
    val totalDonations: Long = 0L,
    @ServerTimestamp val lastScreenedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

enum class SmsAlertStatus(val label: String) {
    SENT("Sent via Twilio"),
    FAILED("Delivery Failed"),
    UNCONFIGURED("Secrets Needed");

    companion object {
        fun fromRaw(raw: String?): SmsAlertStatus =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: FAILED
    }
}

@Keep
@IgnoreExtraProperties
data class SmsAlertRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val requestId: String = "",
    val city: String = "",
    val hospitalName: String = "",
    val bloodType: String = "O+",
    val recipientMasked: String = "",
    val messagePreview: String = "",
    val status: String = "SENT",
    val providerSid: String = "",
    val errorDetail: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ScreeningRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val ageYears: Long = 0L,
    val weightKg: Long = 0L,
    val recentTravelRisk: Boolean = false,
    val medicalConditionRisk: Boolean = false,
    val recentDonationWithin56Days: Boolean = false,
    val eligible: Boolean = false,
    val deferralReason: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BloodRequest(
    @DocumentId val id: String = "",
    val requesterId: String = "",
    val requesterName: String = "",
    val hospitalName: String = "",
    val city: String = "",
    val bloodType: String = "O+",
    val urgency: String = "URGENT",
    val unitsNeeded: Long = 1L,
    val unitsFulfilled: Long = 0L,
    val pledgeCount: Long = 0L,
    val status: String = "OPEN",
    val active: Boolean = true,
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DonationPledge(
    @DocumentId val id: String = "",
    val requestId: String = "",
    val requesterId: String = "",
    val donorId: String = "",
    val donorName: String = "",
    val donorBloodType: String = "O+",
    val hospitalName: String = "",
    val city: String = "",
    val status: String = "PLEDGED",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DonationStation(
    @DocumentId val id: String = "",
    val createdBy: String = "",
    val name: String = "",
    val city: String = "",
    val address: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val hours: String = "",
    val contactLabel: String = "",
    val availableBloodTypes: List<String> = emptyList(),
    val unitsOPlus: Long = 0L,
    val unitsOMinus: Long = 0L,
    val unitsAPlus: Long = 0L,
    val unitsAMinus: Long = 0L,
    val unitsBPlus: Long = 0L,
    val unitsBMinus: Long = 0L,
    val unitsABPlus: Long = 0L,
    val unitsABMinus: Long = 0L,
    val publicListed: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun unitsFor(bloodTypeLabel: String): Long = when (bloodTypeLabel) {
        "O+" -> unitsOPlus
        "O-" -> unitsOMinus
        "A+" -> unitsAPlus
        "A-" -> unitsAMinus
        "B+" -> unitsBPlus
        "B-" -> unitsBMinus
        "AB+" -> unitsABPlus
        "AB-" -> unitsABMinus
        else -> 0L
    }

    fun totalUnits(): Long =
        unitsOPlus + unitsOMinus + unitsAPlus + unitsAMinus +
            unitsBPlus + unitsBMinus + unitsABPlus + unitsABMinus
}

data class ScreeningQuizAnswers(
    val ageYears: Int,
    val weightKg: Int,
    val recentTravelRisk: Boolean,
    val medicalConditionRisk: Boolean,
    val recentDonationWithin56Days: Boolean
)

data class ScreeningEvaluation(
    val eligible: Boolean,
    val passedCriteria: List<String>,
    val failedReasons: List<String>,
    val summaryReason: String,
    val answers: ScreeningQuizAnswers
)

object EligibilityEvaluator {
    fun evaluate(answers: ScreeningQuizAnswers): ScreeningEvaluation {
        val passed = mutableListOf<String>()
        val failed = mutableListOf<String>()

        if (answers.weightKg >= 50) {
            passed += "Weight meets minimum 50 kg (${answers.weightKg} kg)"
        } else {
            failed += "Minimum weight of 50 kg is required (entered ${answers.weightKg} kg)."
        }

        if (answers.ageYears in 18..65) {
            passed += "Age within donor range 18–65 (${answers.ageYears} yrs)"
        } else {
            failed += "Donors must be between 18 and 65 years old (entered ${answers.ageYears})."
        }

        if (!answers.recentTravelRisk) {
            passed += "No high-risk travel deferral in the past 3 months"
        } else {
            failed += "Recent travel to a malaria-risk region requires a temporary deferral."
        }

        if (!answers.medicalConditionRisk) {
            passed += "Medical history & wellness check cleared"
        } else {
            failed += "Active infection, recent surgery, or disqualifying medical history requires deferral."
        }

        if (!answers.recentDonationWithin56Days) {
            passed += "At least 56 days since last whole-blood donation"
        } else {
            failed += "Please wait 56 days between whole-blood donations."
        }

        val summary = if (failed.isEmpty()) "" else failed.first().take(195)
        return ScreeningEvaluation(
            eligible = failed.isEmpty(),
            passedCriteria = passed,
            failedReasons = failed,
            summaryReason = summary,
            answers = answers
        )
    }
}
