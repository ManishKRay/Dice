package com.example.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLEncoder
import java.security.SecureRandom
import java.util.Locale
import java.util.concurrent.TimeUnit

data class SiteConnectionStatus(
    val isConnected: Boolean = false,
    val domain: String = "https://stake.ac",
    val message: String = "Not connected",
    val username: String? = null,
    val httpCode: Int = 0,
    val balances: Map<SupportedCoin, Double> = emptyMap(),
    val vaultBalances: Map<SupportedCoin, Double> = emptyMap(),
    val activeClientSeed: String? = null,
    val activeServerSeedHash: String? = null,
    val activeNonce: Long? = null,
)

data class SiteDiceBetResult(
    val success: Boolean,
    val betId: String? = null,
    val actualBetAmount: Double = 0.0,
    val rolledNumber: Double = 0.0,
    val payout: Double = 0.0,
    val payoutMultiplier: Double = 0.0,
    val profit: Double = 0.0,
    val isWin: Boolean = false,
    val nonce: Long? = null,
    val updatedBalances: Map<SupportedCoin, Double> = emptyMap(),
    val errorMessage: String? = null,
)

data class SiteSeedMutationResult(
    val success: Boolean,
    val clientSeed: String? = null,
    val serverSeedHash: String? = null,
    val nonce: Long? = null,
    val message: String = "",
)

/**
 * Real OkHttp GraphQL client for Stake / Mirror full live sync:
 * - User login + live available & vault balances (including INR & all cryptos)
 * - Active Client Seed, Server Seed Hash & Nonce sync
 * - Live Dice bet placement (diceRoll mutation) returning real website roll, payout, nonce & updated balance
 * - Live Client Seed change (changeClientSeed) & Server Seed rotation (rotateServerSeed)
 * - Live Vault deposits (createVaultDeposit)
 * - Discord/Slack Webhook & Telegram Bot stop alert delivery
 */
class SiteApiRepository {

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .writeTimeout(12, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val secureRandom = SecureRandom()
    private val idChars = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"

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

        val hostName = hostFromNormalized(normalized)

        try {
            val endpoint = resolveEndpoint(platform, normalized)

            // Primary GraphQL query fetches user + active client/server seed + nonce + available & vault balances
            val fullPayload = """{"operationName":"UserBalancesAndSeeds","query":"query UserBalancesAndSeeds { user { id name activeClientSeed { seed } activeServerSeed { seedHash nonce } balances { available { amount currency } vault { amount currency } } } }","variables":{}}"""
            val primary = executeGraphQlConnection(endpoint, normalized, hostName, cleanToken, fullPayload)

            // Fallback if a mirror omits activeClientSeed/activeServerSeed or vault in its schema
            if (!primary.isConnected && primary.httpCode in 200..299 &&
                (primary.message.contains("Cannot query field", ignoreCase = true) ||
                    primary.message.contains("activeClientSeed", ignoreCase = true) ||
                    primary.message.contains("vault", ignoreCase = true))
            ) {
                val fallbackPayload = """{"operationName":"UserBalances","query":"query UserBalances { user { id name balances { available { amount currency } } } }","variables":{}}"""
                return@withContext executeGraphQlConnection(endpoint, normalized, hostName, cleanToken, fallbackPayload)
            }

            primary
        } catch (e: Exception) {
            SiteConnectionStatus(
                isConnected = false,
                domain = normalized,
                message = "Connection failed: ${e.message?.take(80) ?: "network unreachable"}",
            )
        }
    }

    /**
     * Places a real Dice bet on Stake / Primedice via the official GraphQL diceRoll mutation.
     * Uses the website's active seed pair, nonce, target, condition (above/below), and real wallet balance.
     */
    suspend fun placeStakeDiceBet(
        platform: SitePlatformAdapter,
        rawDomain: String,
        accessToken: String,
        amount: Double,
        coin: SupportedCoin,
        target: Double,
        isRollOver: Boolean,
    ): SiteDiceBetResult = withContext(Dispatchers.IO) {
        val normalized = normalizeHttpsUrl(rawDomain)
            ?: return@withContext SiteDiceBetResult(success = false, errorMessage = "Invalid site URL")
        val cleanToken = accessToken.trim()
        if (cleanToken.isEmpty()) {
            return@withContext SiteDiceBetResult(success = false, errorMessage = "Missing API access token")
        }

        val endpoint = resolveEndpoint(platform, normalized)
        val condition = if (isRollOver) "above" else "below"
        val currency = coin.symbol.lowercase(Locale.US)
        val identifier = generateBetIdentifier()
        val formattedAmount = String.format(Locale.US, "%.8f", amount.coerceAtLeast(0.0))
        val formattedTarget = String.format(Locale.US, "%.2f", target.coerceIn(0.01, 99.99))

        val payload = """{"operationName":"DiceRoll","variables":{"amount":$formattedAmount,"target":$formattedTarget,"condition":"$condition","currency":"$currency","identifier":"$identifier"},"query":"mutation DiceRoll(${'$'}amount: Float!, ${'$'}target: Float!, ${'$'}condition: CasinoGameDiceConditionEnum!, ${'$'}currency: CurrencyEnum!, ${'$'}identifier: String!) { diceRoll(amount: ${'$'}amount, target: ${'$'}target, condition: ${'$'}condition, currency: ${'$'}currency, identifier: ${'$'}identifier) { id amount payout payoutMultiplier currency nonce user { balances { available { amount currency } } } state { ... on CasinoGameDice { result target condition } } } }"}"""

        try {
            val request = buildStakeRequest(endpoint, normalized, cleanToken, payload)
            client.newCall(request).execute().use { response ->
                val code = response.code
                val cfMitigated = response.header("cf-mitigated")
                val body = response.body?.string().orEmpty()
                parseDiceBetResponse(
                    betAmount = amount,
                    httpCode = code,
                    cfMitigatedHeader = cfMitigated,
                    body = body,
                    target = target,
                    isRollOver = isRollOver,
                )
            }
        } catch (e: Exception) {
            SiteDiceBetResult(
                success = false,
                errorMessage = "Bet API failed: ${e.message?.take(80) ?: "network error"}",
            )
        }
    }

    /**
     * Changes the active Client Seed directly on the connected Stake / mirror website.
     */
    suspend fun changeStakeClientSeed(
        platform: SitePlatformAdapter,
        rawDomain: String,
        accessToken: String,
        newClientSeed: String,
    ): SiteSeedMutationResult = withContext(Dispatchers.IO) {
        val normalized = normalizeHttpsUrl(rawDomain)
            ?: return@withContext SiteSeedMutationResult(success = false, message = "Invalid site URL")
        val cleanToken = accessToken.trim()
        val safeSeed = newClientSeed.trim()
        if (cleanToken.isEmpty() || safeSeed.isEmpty()) {
            return@withContext SiteSeedMutationResult(success = false, message = "Token and client seed are required")
        }

        val endpoint = resolveEndpoint(platform, normalized)
        val escapedSeed = escapeJsonString(safeSeed)
        val payload = """{"operationName":"ChangeClientSeed","variables":{"seed":"$escapedSeed"},"query":"mutation ChangeClientSeed(${'$'}seed: String!) { changeClientSeed(seed: ${'$'}seed) { seed } }"}"""

        try {
            val request = buildStakeRequest(endpoint, normalized, cleanToken, payload)
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (response.isSuccessful && body.contains("\"changeClientSeed\"", ignoreCase = true)) {
                    val returnedSeed = Regex(""""seed"\s*:\s*"([^"]+)"""").find(body)?.groupValues?.getOrNull(1) ?: safeSeed
                    SiteSeedMutationResult(
                        success = true,
                        clientSeed = returnedSeed,
                        message = "Website client seed synced: $returnedSeed",
                    )
                } else {
                    val err = extractGraphQlError(body) ?: "HTTP ${response.code}"
                    SiteSeedMutationResult(
                        success = false,
                        message = "Site rejected client seed change ($err)",
                    )
                }
            }
        } catch (e: Exception) {
            SiteSeedMutationResult(
                success = false,
                message = "Client seed sync failed: ${e.message?.take(60) ?: "network error"}",
            )
        }
    }

    /**
     * Rotates the Server Seed pair directly on the connected Stake / mirror website.
     * Stake's GraphQL `rotateServerSeed` mutation takes NO arguments; if a custom client seed
     * is provided, we follow up with `changeClientSeed` and re-sync the active seed pair.
     */
    suspend fun rotateStakeServerSeed(
        platform: SitePlatformAdapter,
        rawDomain: String,
        accessToken: String,
        nextClientSeed: String,
    ): SiteSeedMutationResult = withContext(Dispatchers.IO) {
        val normalized = normalizeHttpsUrl(rawDomain)
            ?: return@withContext SiteSeedMutationResult(success = false, message = "Invalid site URL")
        val cleanToken = accessToken.trim()
        val safeSeed = nextClientSeed.trim()
        if (cleanToken.isEmpty()) {
            return@withContext SiteSeedMutationResult(success = false, message = "API access token is required")
        }

        val endpoint = resolveEndpoint(platform, normalized)

        // Primary: Stake's official parameterless rotateServerSeed mutation
        val primaryPayload = """{"operationName":"RotateServerSeed","variables":{},"query":"mutation RotateServerSeed { rotateServerSeed { id seedHash nonce nextSeedHash } }"}"""
        val fallbackPayload = """{"operationName":"RotateServerSeed","variables":{},"query":"mutation RotateServerSeed { rotateServerSeed { seedHash nonce } }"}"""

        try {
            var rotated = false
            var returnedHash: String? = null
            var returnedNonce: Long = 0L
            var lastError: String? = null

            for (payload in listOf(primaryPayload, fallbackPayload)) {
                val request = buildStakeRequest(endpoint, normalized, cleanToken, payload)
                client.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (response.isSuccessful &&
                        body.contains("\"rotateServerSeed\"", ignoreCase = true) &&
                        !Regex(""""rotateServerSeed"\s*:\s*null""").containsMatchIn(body)
                    ) {
                        rotated = true
                        returnedHash = Regex(""""nextSeedHash"\s*:\s*"([^"]+)"""").find(body)?.groupValues?.getOrNull(1)
                            ?: Regex(""""seedHash"\s*:\s*"([^"]+)"""").find(body)?.groupValues?.getOrNull(1)
                        returnedNonce = Regex(""""nonce"\s*:\s*(\d+)""").find(body)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: 0L
                    } else {
                        lastError = extractGraphQlError(body) ?: "HTTP ${response.code}"
                    }
                }
                if (rotated) break
            }

            if (!rotated) {
                return@withContext SiteSeedMutationResult(
                    success = false,
                    message = "Site rejected seed rotation (${lastError ?: "ensure at least 1 bet was placed on current seed"})",
                )
            }

            // Apply custom client seed if provided
            var syncedClientSeed: String? = null
            if (safeSeed.isNotEmpty()) {
                val clientRes = changeStakeClientSeed(platform, rawDomain, cleanToken, safeSeed)
                if (clientRes.success) {
                    syncedClientSeed = clientRes.clientSeed ?: safeSeed
                }
            }

            // Re-fetch authoritative active client seed, server seed hash & nonce from Stake
            val refreshed = testSiteConnection(platform, normalized, cleanToken)
            val finalHash = refreshed.activeServerSeedHash ?: returnedHash
            val finalClient = refreshed.activeClientSeed ?: syncedClientSeed ?: safeSeed.ifEmpty { null }
            val finalNonce = refreshed.activeNonce ?: returnedNonce

            SiteSeedMutationResult(
                success = true,
                clientSeed = finalClient,
                serverSeedHash = finalHash,
                nonce = finalNonce,
                message = "Website seed pair rotated & synced",
            )
        } catch (e: Exception) {
            SiteSeedMutationResult(
                success = false,
                message = "Seed rotation sync failed: ${e.message?.take(60) ?: "network error"}",
            )
        }
    }

    /**
     * Deposits profits directly into the user's real Stake Vault via createVaultDeposit mutation.
     */
    suspend fun depositToSiteVault(
        platform: SitePlatformAdapter,
        rawDomain: String,
        accessToken: String,
        coin: SupportedCoin,
        amount: Double,
    ): Result<String> = withContext(Dispatchers.IO) {
        val normalized = normalizeHttpsUrl(rawDomain) ?: return@withContext Result.failure(IllegalArgumentException("Invalid domain"))
        val cleanToken = accessToken.trim()
        if (cleanToken.isEmpty() || amount <= 0.0) return@withContext Result.failure(IllegalArgumentException("Invalid vault params"))

        val endpoint = resolveEndpoint(platform, normalized)
        val currency = coin.symbol.lowercase(Locale.US)
        val formattedAmount = String.format(Locale.US, "%.8f", amount)
        val payload = """{"operationName":"CreateVaultDeposit","variables":{"currency":"$currency","amount":$formattedAmount},"query":"mutation CreateVaultDeposit(${'$'}currency: CurrencyEnum!, ${'$'}amount: Float!) { createVaultDeposit(currency: ${'$'}currency, amount: ${'$'}amount) { id amount currency } }"}"""

        try {
            val request = buildStakeRequest(endpoint, normalized, cleanToken, payload)
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (response.isSuccessful && body.contains("\"createVaultDeposit\"") && !body.contains("\"createVaultDeposit\":null")) {
                    Result.success("Vaulted $formattedAmount ${coin.symbol} on site")
                } else {
                    Result.failure(IllegalStateException(extractGraphQlError(body) ?: "Vault HTTP ${response.code}"))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun executeGraphQlConnection(
        endpoint: String,
        normalized: String,
        hostName: String,
        cleanToken: String,
        payload: String,
    ): SiteConnectionStatus {
        val request = buildStakeRequest(endpoint, normalized, cleanToken, payload)
        client.newCall(request).execute().use { response ->
            val code = response.code
            val cfMitigated = response.header("cf-mitigated")
            val body = response.body?.string().orEmpty()
            return parseSiteResponse(
                normalizedDomain = normalized,
                hostName = hostName,
                httpCode = code,
                cfMitigatedHeader = cfMitigated,
                body = body,
            )
        }
    }

    private fun buildStakeRequest(
        endpoint: String,
        normalized: String,
        cleanToken: String,
        payload: String,
    ): Request {
        return Request.Builder()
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
    }

    private fun resolveEndpoint(platform: SitePlatformAdapter, normalized: String): String {
        return when (platform) {
            SitePlatformAdapter.STAKE, SitePlatformAdapter.PRIMEDICE -> "$normalized/_api/graphql"
            SitePlatformAdapter.NINE_NINE_NINE_DICE -> "$normalized/api/web.aspx"
            SitePlatformAdapter.BITSLER -> "$normalized/api/getuserstats"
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
        if (isCloudflareChallenge(httpCode, cfMitigatedHeader, trimmed)) {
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
        if (Regex(""""user"\s*:\s*null""").containsMatchIn(trimmed)) {
            return SiteConnectionStatus(
                isConnected = false,
                domain = normalizedDomain,
                httpCode = httpCode,
                message = "Reached $hostName (HTTP 200), but API token was rejected (user: null)",
            )
        }

        val userStartIdx = Regex(""""user"\s*:\s*\{""").find(trimmed)?.range?.first
        if (userStartIdx != null) {
            val userSub = trimmed.substring(userStartIdx)
            val nameMatch = Regex(""""name"\s*:\s*"([^"]+)"""").find(userSub)?.groupValues?.getOrNull(1)
            val idMatch = Regex(""""id"\s*:\s*"([^"]+)"""").find(userSub)?.groupValues?.getOrNull(1)

            if (!nameMatch.isNullOrBlank() || !idMatch.isNullOrBlank()) {
                val label = nameMatch ?: idMatch!!
                val availableBalances = extractCurrencyBalances(userSub, "available")
                val vaultBalances = extractCurrencyBalances(userSub, "vault")

                val clientSeedBlock = Regex(""""activeClientSeed"\s*:\s*\{([^}]*)\}""").find(userSub)?.groupValues?.getOrNull(1)
                val activeClientSeed = clientSeedBlock?.let {
                    Regex(""""seed"\s*:\s*"([^"]+)"""").find(it)?.groupValues?.getOrNull(1)
                }

                val serverSeedBlock = Regex(""""activeServerSeed"\s*:\s*\{([^}]*)\}""").find(userSub)?.groupValues?.getOrNull(1)
                val activeServerSeedHash = serverSeedBlock?.let {
                    Regex(""""seedHash"\s*:\s*"([^"]+)"""").find(it)?.groupValues?.getOrNull(1)
                }
                val activeNonce = serverSeedBlock?.let {
                    Regex(""""nonce"\s*:\s*(\d+)""").find(it)?.groupValues?.getOrNull(1)?.toLongOrNull()
                }

                val parts = mutableListOf("Connected to $hostName as $label")
                if (availableBalances.isNotEmpty()) parts.add("${availableBalances.size} wallets synced")
                if (!activeClientSeed.isNullOrBlank()) parts.add("seed synced")

                return SiteConnectionStatus(
                    isConnected = true,
                    domain = normalizedDomain,
                    httpCode = httpCode,
                    username = label,
                    balances = availableBalances,
                    vaultBalances = vaultBalances,
                    activeClientSeed = activeClientSeed,
                    activeServerSeedHash = activeServerSeedHash,
                    activeNonce = activeNonce,
                    message = parts.joinToString(" • "),
                )
            }
        }

        val gqlErr = extractGraphQlError(trimmed)
        if (!gqlErr.isNullOrBlank()) {
            return SiteConnectionStatus(
                isConnected = false,
                domain = normalizedDomain,
                httpCode = httpCode,
                message = "$hostName error: ${gqlErr.take(80)}",
            )
        }

        return SiteConnectionStatus(
            isConnected = false,
            domain = normalizedDomain,
            httpCode = httpCode,
            message = "Host reached ($httpCode) — unexpected response (verify token or mirror)",
        )
    }

    internal fun parseDiceBetResponse(
        betAmount: Double,
        httpCode: Int,
        cfMitigatedHeader: String?,
        body: String,
        target: Double? = null,
        isRollOver: Boolean = true,
    ): SiteDiceBetResult {
        val trimmed = body.trim()
        if (isCloudflareChallenge(httpCode, cfMitigatedHeader, trimmed)) {
            return SiteDiceBetResult(
                success = false,
                errorMessage = "Cloudflare blocked bet (HTTP 403) — switch mirror or refresh session",
            )
        }
        if (httpCode == 429) {
            return SiteDiceBetResult(
                success = false,
                errorMessage = "Rate limited by site (HTTP 429) — slow down Bot Speed",
            )
        }
        if (httpCode !in 200..299) {
            return SiteDiceBetResult(
                success = false,
                errorMessage = "Site bet rejected (HTTP $httpCode)",
            )
        }

        val diceStartIdx = Regex(""""diceRoll"\s*:\s*\{""").find(trimmed)?.range?.first
        if (diceStartIdx == null) {
            val err = extractGraphQlError(trimmed) ?: "Bet rejected by site (empty diceRoll)"
            return SiteDiceBetResult(success = false, errorMessage = err.take(90))
        }

        val diceSub = trimmed.substring(diceStartIdx)
        val diceHeader = diceSub.substringBefore("\"user\"")
        val numPattern = """([+-]?\d+(?:\.\d+)?(?:[eE][+-]?\d+)?)"""

        val actualAmount = Regex(""""amount"\s*:\s*"?$numPattern"?""").find(diceHeader)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
            ?.takeIf { !it.isNaN() && !it.isInfinite() && it >= 0.0 }
            ?: betAmount.coerceAtLeast(0.0)
        val resultNum = Regex(""""result"\s*:\s*"?$numPattern"?""").find(diceSub)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
            ?: return SiteDiceBetResult(success = false, errorMessage = "Site returned no roll result")
        val payout = Regex(""""payout"\s*:\s*"?$numPattern"?""").find(diceHeader)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
            ?: Regex(""""payout"\s*:\s*"?$numPattern"?""").find(diceSub)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
            ?: 0.0
        val payoutMult = Regex(""""payoutMultiplier"\s*:\s*"?$numPattern"?""").find(diceHeader)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
            ?: Regex(""""payoutMultiplier"\s*:\s*"?$numPattern"?""").find(diceSub)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
            ?: 0.0
        val betId = Regex(""""id"\s*:\s*"([^"]+)"""").find(diceHeader)?.groupValues?.getOrNull(1)
        val nonce = Regex(""""nonce"\s*:\s*(\d+)""").find(diceHeader)?.groupValues?.getOrNull(1)?.toLongOrNull()
        val updatedBalances = extractCurrencyBalances(diceSub, "available")

        val isWin = when {
            payout > 0.0 || payoutMult > 0.0 -> true
            actualAmount <= 0.0 && target != null -> com.example.engine.ProvablyFairEngine.isWinningRoll(
                roll = resultNum.coerceIn(0.0, 100.0),
                target = target,
                isRollOver = isRollOver,
            )
            else -> false
        }
        val profit = payout - actualAmount

        return SiteDiceBetResult(
            success = true,
            betId = betId,
            actualBetAmount = actualAmount,
            rolledNumber = resultNum.coerceIn(0.0, 100.0),
            payout = payout.coerceAtLeast(0.0),
            payoutMultiplier = payoutMult.coerceAtLeast(0.0),
            profit = profit,
            isWin = isWin,
            nonce = nonce,
            updatedBalances = updatedBalances,
        )
    }

    private fun isCloudflareChallenge(httpCode: Int, cfMitigatedHeader: String?, trimmedBody: String): Boolean {
        return httpCode == 403 && (
            !cfMitigatedHeader.isNullOrBlank() ||
                trimmedBody.contains("Just a moment", ignoreCase = true) ||
                trimmedBody.contains("cloudflare", ignoreCase = true) ||
                trimmedBody.startsWith("<!DOCTYPE html", ignoreCase = true) ||
                trimmedBody.startsWith("<html", ignoreCase = true)
            )
    }

    private fun extractGraphQlError(body: String): String? {
        return Regex(""""message"\s*:\s*"([^"]+)"""").find(body)?.groupValues?.getOrNull(1)
    }

    /**
     * Extracts {"amount": 123.45, "currency": "inr"} (in either key order, including scientific notation)
     * inside each "available":{...} or "vault":{...} object from Stake GraphQL responses.
     */
    private fun extractCurrencyBalances(json: String, fieldName: String): Map<SupportedCoin, Double> {
        val result = linkedMapOf<SupportedCoin, Double>()
        val blockRegex = Regex(""""$fieldName"\s*:\s*\{([^}]*)\}""")
        val amountRegex = Regex(""""amount"\s*:\s*"?([+-]?\d+(?:\.\d+)?(?:[eE][+-]?\d+)?)"?""")
        val currencyRegex = Regex(""""currency"\s*:\s*"([A-Za-z0-9]+)"""" )

        blockRegex.findAll(json).forEach { match ->
            val block = match.groupValues[1]
            val currencyRaw = currencyRegex.find(block)?.groupValues?.getOrNull(1) ?: return@forEach
            val amountRaw = amountRegex.find(block)?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: return@forEach
            val coin = SupportedCoin.fromSymbolOrNull(currencyRaw) ?: return@forEach
            if (!amountRaw.isNaN() && !amountRaw.isInfinite()) {
                result[coin] = amountRaw.coerceAtLeast(0.0)
            }
        }
        return result
    }

    private fun generateBetIdentifier(): String {
        return buildString(21) {
            repeat(21) {
                append(idChars[secureRandom.nextInt(idChars.length)])
            }
        }
    }

    private fun hostFromNormalized(normalized: String): String {
        return normalized.removePrefix("https://").removePrefix("http://").substringBefore("/")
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

    suspend fun postToDiscordWebhook(
        webhookUrl: String,
        message: String,
    ): Result<String> = withContext(Dispatchers.IO) {
        val safeUrl = normalizeHttpsUrl(webhookUrl)
            ?: return@withContext Result.failure(IllegalArgumentException("Set a valid Discord Webhook URL in Alerts tab first"))
        try {
            val escaped = escapeJsonString(message)
            val body = """{"content":"$escaped"}"""
            val req = Request.Builder()
                .url(safeUrl)
                .post(body.toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    Result.success("Strategy posted to Discord")
                } else {
                    Result.failure(IllegalStateException("Discord Webhook HTTP ${resp.code}"))
                }
            }
        } catch (e: Exception) {
            Result.failure(IllegalStateException("Discord post failed: ${e.message ?: "network error"}"))
        }
    }

    suspend fun postToTelegramBot(
        telegramBotToken: String,
        telegramChatId: String,
        message: String,
    ): Result<String> = withContext(Dispatchers.IO) {
        val token = telegramBotToken.trim()
        val chatId = telegramChatId.trim()
        if (token.isEmpty() || chatId.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Set Telegram Bot Token & Chat ID in Alerts tab first"))
        }
        try {
            val escapedChatId = escapeJsonString(chatId)
            val escapedText = escapeJsonString(message)
            val body = """{"chat_id":"$escapedChatId","text":"$escapedText","disable_web_page_preview":true}"""
            val req = Request.Builder()
                .url("https://api.telegram.org/bot$token/sendMessage")
                .post(body.toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    Result.success("Strategy sent to Telegram")
                } else {
                    Result.failure(IllegalStateException("Telegram Bot HTTP ${resp.code}"))
                }
            }
        } catch (e: Exception) {
            Result.failure(IllegalStateException("Telegram post failed: ${e.message ?: "network error"}"))
        }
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
