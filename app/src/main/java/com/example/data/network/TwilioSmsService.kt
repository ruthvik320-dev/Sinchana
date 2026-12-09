package com.example.data.network

import android.util.Log
import com.example.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

sealed interface TwilioSendResult {
    val recipientMasked: String
    val messageBody: String

    data class Sent(
        val sid: String,
        override val recipientMasked: String,
        override val messageBody: String
    ) : TwilioSendResult

    data class Unconfigured(
        val reason: String,
        override val recipientMasked: String,
        override val messageBody: String
    ) : TwilioSendResult

    data class Failed(
        val errorMessage: String,
        override val recipientMasked: String,
        override val messageBody: String
    ) : TwilioSendResult
}

class TwilioSmsService(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()
) {
    fun isConfigured(): Boolean {
        val sid = BuildConfig.TWILIO_ACCOUNT_SID.trim()
        val token = BuildConfig.TWILIO_AUTH_TOKEN.trim()
        val from = BuildConfig.TWILIO_FROM_NUMBER.trim()
        return sid.isNotEmpty() && !sid.startsWith("MY_TWILIO_") &&
            token.isNotEmpty() && !token.startsWith("MY_TWILIO_") &&
            from.isNotEmpty() && !from.startsWith("MY_TWILIO_")
    }

    suspend fun sendCriticalBloodAlert(
        recipientPhone: String,
        bloodType: String,
        hospitalName: String,
        city: String,
        unitsNeeded: Long
    ): TwilioSendResult = withContext(Dispatchers.IO) {
        val masked = maskPhoneNumber(recipientPhone)
        val messageBody =
            "PulseLink CRITICAL ALERT ($city): $hospitalName urgently needs $unitsNeeded unit(s) of $bloodType blood. Open PulseLink to pledge."
                .take(300)

        if (!isConfigured()) {
            Log.w(TAG, "Twilio secrets are not configured in AI Studio Secrets; skipping HTTP call.")
            return@withContext TwilioSendResult.Unconfigured(
                reason = "Set TWILIO_ACCOUNT_SID, TWILIO_AUTH_TOKEN, and TWILIO_FROM_NUMBER in AI Studio Secrets.",
                recipientMasked = masked,
                messageBody = messageBody
            )
        }

        val formattedTo = normalizeE164(recipientPhone)
            ?: return@withContext TwilioSendResult.Failed(
                errorMessage = "Donor phone number is invalid for SMS delivery.",
                recipientMasked = masked,
                messageBody = messageBody
            )

        val accountSid = BuildConfig.TWILIO_ACCOUNT_SID.trim()
        val authToken = BuildConfig.TWILIO_AUTH_TOKEN.trim()
        val fromNumber = normalizeE164(BuildConfig.TWILIO_FROM_NUMBER.trim())
            ?: BuildConfig.TWILIO_FROM_NUMBER.trim()

        try {
            val formBody = FormBody.Builder()
                .add("To", formattedTo)
                .add("From", fromNumber)
                .add("Body", messageBody)
                .build()

            val request = Request.Builder()
                .url("https://api.twilio.com/2010-04-01/Accounts/$accountSid/Messages.json")
                .header("Authorization", Credentials.basic(accountSid, authToken))
                .post(formBody)
                .build()

            client.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                val json = runCatching { JSONObject(rawBody) }.getOrNull()
                if (response.isSuccessful) {
                    val sid = json?.optString("sid").orEmpty().take(80)
                    TwilioSendResult.Sent(
                        sid = sid,
                        recipientMasked = masked,
                        messageBody = messageBody
                    )
                } else {
                    val apiMessage = json?.optString("message")
                        ?.takeIf { it.isNotBlank() }
                        ?: "Twilio HTTP ${response.code}"
                    Log.w(TAG, "Twilio API rejected SMS dispatch: HTTP ${response.code}")
                    TwilioSendResult.Failed(
                        errorMessage = apiMessage.take(195),
                        recipientMasked = masked,
                        messageBody = messageBody
                    )
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Twilio SMS network failure", e)
            TwilioSendResult.Failed(
                errorMessage = (e.localizedMessage ?: "Network error contacting Twilio").take(195),
                recipientMasked = masked,
                messageBody = messageBody
            )
        }
    }

    fun normalizeE164(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val digitsOnly = trimmed.filter { it.isDigit() }
        if (digitsOnly.length < 7) return null
        return when {
            trimmed.startsWith("+") && digitsOnly.length in 7..15 -> "+$digitsOnly"
            digitsOnly.length == 10 -> "+1$digitsOnly"
            digitsOnly.length in 11..15 -> "+$digitsOnly"
            else -> null
        }
    }

    fun maskPhoneNumber(raw: String): String {
        val digits = raw.filter { it.isDigit() }
        return if (digits.length >= 4) {
            "***${digits.takeLast(4)}"
        } else {
            "***"
        }
    }

    private companion object {
        const val TAG = "TwilioSmsService"
    }
}
