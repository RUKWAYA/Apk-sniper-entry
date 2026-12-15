package com.example.data.remote

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class NowPaymentsStatusDto(
    @Json(name = "message") val message: String? = null,
)

@JsonClass(generateAdapter = true)
data class NowPaymentsMinAmountDto(
    @Json(name = "currency_from") val currencyFrom: String? = null,
    @Json(name = "currency_to") val currencyTo: String? = null,
    @Json(name = "min_amount") val minAmount: Double? = null,
    @Json(name = "fiat_equivalent") val fiatEquivalent: Double? = null,
)

@JsonClass(generateAdapter = true)
data class NowPaymentsCreateRequestDto(
    @Json(name = "price_amount") val priceAmount: Double,
    @Json(name = "price_currency") val priceCurrency: String = "usd",
    @Json(name = "pay_currency") val payCurrency: String,
    @Json(name = "order_id") val orderId: String,
    @Json(name = "order_description") val orderDescription: String,
    @Json(name = "ipn_callback_url") val ipnCallbackUrl: String,
)

@JsonClass(generateAdapter = true)
data class NowPaymentsPaymentDto(
    @Json(name = "payment_id") val paymentId: Any? = null,
    @Json(name = "payment_status") val paymentStatus: String? = null,
    @Json(name = "pay_address") val payAddress: String? = null,
    @Json(name = "price_amount") val priceAmount: Double? = null,
    @Json(name = "price_currency") val priceCurrency: String? = null,
    @Json(name = "pay_amount") val payAmount: Double? = null,
    @Json(name = "pay_currency") val payCurrency: String? = null,
    @Json(name = "order_id") val orderId: String? = null,
    @Json(name = "order_description") val orderDescription: String? = null,
    @Json(name = "expiration_estimate_date") val expirationEstimateDate: String? = null,
) {
    fun normalizedPaymentId(): String? = when (val raw = paymentId) {
        is String -> raw.trim().takeIf { it.isNotEmpty() }
        is Number -> raw.toLong().toString()
        else -> null
    }
}

interface NowPaymentsApiService {

    @GET("v1/status")
    suspend fun getApiStatus(): Response<NowPaymentsStatusDto>

    @GET("v1/min-amount")
    suspend fun getMinAmount(
        @Header("x-api-key") apiKey: String,
        @Query("currency_from") currencyFrom: String = "usd",
        @Query("currency_to") currencyTo: String,
    ): Response<NowPaymentsMinAmountDto>

    @POST("v1/payment")
    suspend fun createPayment(
        @Header("x-api-key") apiKey: String,
        @Body request: NowPaymentsCreateRequestDto,
    ): Response<NowPaymentsPaymentDto>

    @GET("v1/payment/{paymentId}")
    suspend fun getPaymentStatus(
        @Header("x-api-key") apiKey: String,
        @Path("paymentId") paymentId: String,
    ): Response<NowPaymentsPaymentDto>

    companion object {
        const val BASE_URL = "https://api.nowpayments.io/"

        fun create(): NowPaymentsApiService {
            val client = OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .writeTimeout(15, TimeUnit.SECONDS)
                .addInterceptor { chain ->
                    val request = chain.request().newBuilder()
                        .header("Accept", "application/json")
                        .header("Content-Type", "application/json")
                        .build()
                    chain.proceed(request)
                }
                .build()

            val moshi = Moshi.Builder()
                .addLast(KotlinJsonAdapterFactory())
                .build()

            return Retrofit.Builder()
                .baseUrl(BASE_URL)
                .client(client)
                .addConverterFactory(MoshiConverterFactory.create(moshi))
                .build()
                .create(NowPaymentsApiService::class.java)
        }
    }
}
