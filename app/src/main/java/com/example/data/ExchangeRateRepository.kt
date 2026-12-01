package com.example.data

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

data class CoinRate(
    val usd: Double,
    val inr: Double,
)

interface CoinGeckoPriceApi {
    @GET("simple/price")
    suspend fun getSimplePrices(
        @Query("ids") ids: String,
        @Query("vs_currencies") currencies: String = "usd,inr",
    ): Map<String, Map<String, Double>>
}

class ExchangeRateRepository {
    private val okHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .build()
    }

    private val moshi by lazy {
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    private val api: CoinGeckoPriceApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://api.coingecko.com/api/v3/")
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(CoinGeckoPriceApi::class.java)
    }

    fun defaultRates(): Map<SupportedCoin, CoinRate> = Companion.defaultRates()

    companion object {
        fun defaultRates(): Map<SupportedCoin, CoinRate> {
            return SupportedCoin.entries.associateWith { coin ->
                if (coin == SupportedCoin.INR) {
                    CoinRate(
                        usd = 1.0 / SupportedCoin.DEFAULT_USD_TO_INR,
                        inr = 1.0,
                    )
                } else {
                    CoinRate(
                        usd = coin.defaultUsdRate,
                        inr = coin.defaultUsdRate * SupportedCoin.DEFAULT_USD_TO_INR,
                    )
                }
            }
        }
    }

    suspend fun fetchLiveRates(): Result<Map<SupportedCoin, CoinRate>> = withContext(Dispatchers.IO) {
        try {
            val ids = SupportedCoin.entries
                .map { it.coinGeckoId }
                .filter { it.isNotBlank() }
                .joinToString(",")
            val response = api.getSimplePrices(ids = ids)
            val fallback = defaultRates()
            val liveUsdToInr = response[SupportedCoin.USDT.coinGeckoId]?.get("inr")
                ?.takeIf { it > 0.0 }
                ?: SupportedCoin.DEFAULT_USD_TO_INR
            val mapped = SupportedCoin.entries.associateWith { coin ->
                if (coin == SupportedCoin.INR) {
                    CoinRate(usd = 1.0 / liveUsdToInr, inr = 1.0)
                } else {
                    val entry = response[coin.coinGeckoId]
                    val usd = entry?.get("usd") ?: fallback[coin]!!.usd
                    val inr = entry?.get("inr") ?: (usd * liveUsdToInr)
                    CoinRate(usd = usd, inr = inr)
                }
            }
            Result.success(mapped)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
