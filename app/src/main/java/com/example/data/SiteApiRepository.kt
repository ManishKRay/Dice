package com.example.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class SiteConnectionStatus(
    val isConnected: Boolean = false,
    val domain: String = "https://stake.ac",
    val message: String = "Not connected",
    val username: String? = null,
    val httpCode: Int = 0,
)

/**
 * Real OkHttp client for Stake / Mirror GraphQL API token validation
 * plus optional Discord/Slack Webhook & Telegram Bot stop alert delivery.
 */
class SiteApiRepository {

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun testSiteConnection(
        platform: SitePlatformAdapter,
        rawDomain: String,
        accessToken: String,
    ): SiteConnectionStatus = withContext(Dispatchers.IO) {
        val normalized = normalizeHttpsUrl(rawDomain)
            ?: return@withContext SiteConnectionStatus(
                isConnected = false,
                domain = rawDomain,
                message = "Enter a valid HTTPS domain (e.g. https://stake.ac)",
            )

        val cleanToken = accessToken.trim()
        if (cleanToken.isEmpty()) {
            return@withContext SiteConnectionStatus(
                isConnected = false,
                domain = normalized,
                message = "Enter your API access token to connect to ${platform.label}",
            )
        }

        val hostName = normalized.removePrefix("https://").removePrefix("http://").substringBefore("/")

        try {
            val endpoint = when (platform) {
                SitePlatformAdapter.STAKE, SitePlatformAdapter.PRIMEDICE -> "$normalized/_api/graphql"
                SitePlatformAdapter.NINE_NINE_NINE_DICE -> "$normalized/api/web.aspx"
                SitePlatformAdapter.BITSLER -> "$normalized/api/getuserstats"
            }

            val payload = """{"operationName":"UserBalances","query":"query UserBalances { user { id name } }","variables":{}}"""

            val request = Request.Builder()
                .url(endpoint)
                .header("x-access-token", cleanToken)
                .header("Accept", "application/json")
                .header("Content-Type", "application/json")
                .header("Origin", normalized)
                .header("Referer", "$normalized/")
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36",
                )
                .post(payload.toRequestBody(jsonMediaType))
                .build()

            client.newCall(request).execute().use { response ->
                val code = response.code
                val cfMitigated = response.header("cf-mitigated")
                val body = response.body?.string().orEmpty()
                parseSiteResponse(
                    normalizedDomain = normalized,
                    hostName = hostName,
                    httpCode = code,
                    cfMitigatedHeader = cfMitigated,
                    body = body,
                )
            }
        } catch (e: Exception) {
            SiteConnectionStatus(
                isConnected = false,
                domain = normalized,
                message = "Connection failed: ${e.message?.take(80) ?: "network unreachable"}",
            )
        }
    }

    internal fun parseSiteResponse(
        normalizedDomain: String,
        hostName: String,
        httpCode: Int,
        cfMitigatedHeader: String?,
        body: String,
    ): SiteConnectionStatus {
        val trimmed = body.trim()
        val isCloudflare = httpCode == 403 && (
            !cfMitigatedHeader.isNullOrBlank() ||
                trimmed.contains("Just a moment", ignoreCase = true) ||
                trimmed.contains("cloudflare", ignoreCase = true) ||
                trimmed.startsWith("<!DOCTYPE html", ignoreCase = true) ||
                trimmed.startsWith("<html", ignoreCase = true)
            )
        if (isCloudflare) {
            return SiteConnectionStatus(
                isConnected = false,
                domain = normalizedDomain,
                httpCode = httpCode,
                message = "Cloudflare protection blocked API on $hostName (HTTP 403) — try another mirror or device IP",
            )
        }

        if (httpCode == 401 || httpCode == 403) {
            return SiteConnectionStatus(
                isConnected = false,
                domain = normalizedDomain,
                httpCode = httpCode,
                message = "Access rejected by $hostName (HTTP $httpCode) — token invalid, expired, or geo-restricted",
            )
        }

        if (httpCode !in 200..299) {
            return SiteConnectionStatus(
                isConnected = false,
                domain = normalizedDomain,
                httpCode = httpCode,
                message = "Host $hostName returned HTTP $httpCode — verify mirror or token",
            )
        }

        // Stake GraphQL returns {"data":{"user":null}} with HTTP 200 when the API token is invalid/expired
        val userNullRegex = Regex(""""user"\s*:\s*null""")
        if (userNullRegex.containsMatchIn(trimmed)) {
            return SiteConnectionStatus(
                isConnected = false,
                domain = normalizedDomain,
                httpCode = httpCode,
                message = "Reached $hostName (HTTP 200), but API token was rejected (user: null)",
            )
        }

        // Extract authenticated user name / id inside the "user":{...} object
        val userObjectRegex = Regex(""""user"\s*:\s*\{([^}]*)\}""")
        val userBlock = userObjectRegex.find(trimmed)?.groupValues?.getOrNull(1)
        if (!userBlock.isNullOrBlank()) {
            val nameMatch = Regex(""""name"\s*:\s*"([^"]+)"""").find(userBlock)?.groupValues?.getOrNull(1)
            val idMatch = Regex(""""id"\s*:\s*"([^"]+)"""").find(userBlock)?.groupValues?.getOrNull(1)
            if (!nameMatch.isNullOrBlank() || !idMatch.isNullOrBlank()) {
                val label = nameMatch ?: idMatch!!
                return SiteConnectionStatus(
                    isConnected = true,
                    domain = normalizedDomain,
                    httpCode = httpCode,
                    username = label,
                    message = "Connected to $hostName as $label (HTTP $httpCode)",
                )
            }
        }

        // Check for explicit GraphQL errors message
        val gqlErr = Regex(""""message"\s*:\s*"([^"]+)"""").find(trimmed)?.groupValues?.getOrNull(1)
        if (!gqlErr.isNullOrBlank()) {
            return SiteConnectionStatus(
                isConnected = false,
                domain = normalizedDomain,
                httpCode = httpCode,
                message = "$hostName error: ${gqlErr.take(70)}",
            )
        }

        return SiteConnectionStatus(
            isConnected = false,
            domain = normalizedDomain,
            httpCode = httpCode,
            message = "Host reached ($httpCode) — unexpected response (verify token or mirror)",
        )
    }

    suspend fun sendStopAlert(
        webhookUrl: String,
        telegramBotToken: String,
        telegramChatId: String,
        message: String,
    ): String = withContext(Dispatchers.IO) {
        val results = mutableListOf<String>()

        if (webhookUrl.isNotBlank()) {
            val safeUrl = normalizeHttpsUrl(webhookUrl)
            if (safeUrl != null) {
                try {
                    val escaped = escapeJsonString("[DiceBot] $message")
                    val body = """{"content":"$escaped","text":"$escaped"}"""
                    val req = Request.Builder()
                        .url(safeUrl)
                        .post(body.toRequestBody(jsonMediaType))
                        .build()
                    client.newCall(req).execute().use { resp ->
                        results.add(if (resp.isSuccessful) "Webhook sent" else "Webhook HTTP ${resp.code}")
                    }
                } catch (_: Exception) {
                    results.add("Webhook failed")
                }
            }
        }

        if (telegramBotToken.isNotBlank() && telegramChatId.isNotBlank()) {
            try {
                val encodedText = URLEncoder.encode("[DiceBot] $message", "UTF-8")
                val url = "https://api.telegram.org/bot${telegramBotToken.trim()}/sendMessage" +
                    "?chat_id=${telegramChatId.trim()}&text=$encodedText"
                val req = Request.Builder().url(url).get().build()
                client.newCall(req).execute().use { resp ->
                    results.add(if (resp.isSuccessful) "Telegram sent" else "Telegram HTTP ${resp.code}")
                }
            } catch (_: Exception) {
                results.add("Telegram failed")
            }
        }

        if (results.isEmpty()) "Configure Webhook URL or Telegram Bot first" else results.joinToString(" • ")
    }

    fun normalizeHttpsUrl(raw: String): String? {
        val trimmed = raw.trim().trimEnd('/')
        if (trimmed.isEmpty()) return null
        val withScheme = when {
            trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            trimmed.startsWith("http://", ignoreCase = true) -> "https://" + trimmed.removePrefix("http://")
            else -> "https://$trimmed"
        }
        return if (withScheme.length > 10 && withScheme.contains('.')) withScheme else null
    }

    private fun escapeJsonString(input: String): String = buildString {
        input.forEach { ch ->
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> append(ch)
            }
        }
    }
}
