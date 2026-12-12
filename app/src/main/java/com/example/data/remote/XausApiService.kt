package com.example.data.remote

import com.squareup.moshi.Moshi
import okhttp3.OkHttpClient
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

interface XausApiService {

    @GET("api/v1/spot")
    suspend fun getSpot(
        @Query("compact") compact: Int = 1,
    ): Response<SpotResponseDto>

    @GET("api/v1/chart")
    suspend fun getChart(
        @Query("symbol") symbol: String = "xau",
        @Query("range") range: String,
        @Query("interval") interval: String,
    ): Response<ChartResponseDto>

    @GET("api/v1/history")
    suspend fun getHistory(
        @Query("days") days: Int = 370,
    ): Response<HistoryResponseDto>

    companion object {
        const val BASE_URL = "https://xaus.com/"

        fun create(): XausApiService {
            val client = OkHttpClient.Builder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .writeTimeout(10, TimeUnit.SECONDS)
                .addInterceptor { chain ->
                    val request = chain.request().newBuilder()
                        .header("Accept", "application/json")
                        .header("User-Agent", "SniperEntry-Android/1.0")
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
                .create(XausApiService::class.java)
        }
    }
}
