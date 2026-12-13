package com.example.data.remote

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import okhttp3.OkHttpClient
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class YahooChartEnvelopeDto(
    @Json(name = "chart") val chart: YahooChartBodyDto? = null,
)

@JsonClass(generateAdapter = true)
data class YahooChartBodyDto(
    @Json(name = "result") val result: List<YahooChartResultDto>? = null,
)

@JsonClass(generateAdapter = true)
data class YahooChartResultDto(
    @Json(name = "meta") val meta: YahooChartMetaDto? = null,
    @Json(name = "timestamp") val timestamp: List<Long>? = null,
    @Json(name = "indicators") val indicators: YahooIndicatorsDto? = null,
)

@JsonClass(generateAdapter = true)
data class YahooChartMetaDto(
    @Json(name = "symbol") val symbol: String? = null,
    @Json(name = "currency") val currency: String? = null,
    @Json(name = "regularMarketPrice") val regularMarketPrice: Double? = null,
    @Json(name = "chartPreviousClose") val chartPreviousClose: Double? = null,
    @Json(name = "regularMarketTime") val regularMarketTime: Long? = null,
)

@JsonClass(generateAdapter = true)
data class YahooIndicatorsDto(
    @Json(name = "quote") val quote: List<YahooQuoteSeriesDto>? = null,
)

@JsonClass(generateAdapter = true)
data class YahooQuoteSeriesDto(
    @Json(name = "open") val open: List<Double?>? = null,
    @Json(name = "high") val high: List<Double?>? = null,
    @Json(name = "low") val low: List<Double?>? = null,
    @Json(name = "close") val close: List<Double?>? = null,
    @Json(name = "volume") val volume: List<Double?>? = null,
)

interface YahooForexApiService {

    @GET("v8/finance/chart/{symbol}")
    suspend fun getForexChart(
        @Path("symbol") symbol: String,
        @Query("range") range: String,
        @Query("interval") interval: String,
    ): Response<YahooChartEnvelopeDto>

    companion object {
        const val BASE_URL = "https://query1.finance.yahoo.com/"

        fun create(): YahooForexApiService {
            val client = OkHttpClient.Builder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .writeTimeout(10, TimeUnit.SECONDS)
                .addInterceptor { chain ->
                    val request = chain.request().newBuilder()
                        .header("Accept", "application/json")
                        .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) SniperEntry/1.0")
                        .build()
                    chain.proceed(request)
                }
                .build()

            val moshi = Moshi.Builder().build()

            return Retrofit.Builder()
                .baseUrl(BASE_URL)
                .client(client)
                .addConverterFactory(MoshiConverterFactory.create(moshi))
                .build()
                .create(YahooForexApiService::class.java)
        }
    }
}
