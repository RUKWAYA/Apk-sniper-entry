package com.example.data.remote

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class DataStateDto(
    @Json(name = "status") val status: String? = null,
    @Json(name = "as_of") val asOf: String? = null,
    @Json(name = "source") val source: String? = null,
    @Json(name = "age_seconds") val ageSeconds: Long? = null,
)

@JsonClass(generateAdapter = true)
data class XauUnitPriceDto(
    @Json(name = "price") val price: Double? = null,
    @Json(name = "currency") val currency: String? = null,
    @Json(name = "unit") val unit: String? = null,
)

@JsonClass(generateAdapter = true)
data class SpotResponseDto(
    @Json(name = "xau") val xau: XauUnitPriceDto? = null,
    @Json(name = "spot_usd_oz") val spotUsdOz: Double? = null,
    @Json(name = "per_gram_usd") val perGramUsd: Double? = null,
    @Json(name = "per_kg_usd") val perKgUsd: Double? = null,
    @Json(name = "silver_usd_oz") val silverUsdOz: Double? = null,
    @Json(name = "gold_silver_ratio") val goldSilverRatio: Double? = null,
    @Json(name = "xaut_usd") val xautUsd: Double? = null,
    @Json(name = "paxg_usd") val paxgUsd: Double? = null,
    @Json(name = "btc_usd") val btcUsd: Double? = null,
    @Json(name = "btc_gold_oz") val btcGoldOz: Double? = null,
    @Json(name = "btc_gold_kg") val btcGoldKg: Double? = null,
    @Json(name = "btc_market_cap_usd") val btcMarketCapUsd: Double? = null,
    @Json(name = "gold_market_cap_usd") val goldMarketCapUsd: Double? = null,
    @Json(name = "btc_vs_gold_mcap_pct") val btcVsGoldMcapPct: Double? = null,
    @Json(name = "bitcoin_gold_parity_usd") val bitcoinGoldParityUsd: Double? = null,
    @Json(name = "updated_at") val updatedAt: String? = null,
    @Json(name = "price_as_of") val priceAsOf: String? = null,
    @Json(name = "stale") val stale: Boolean? = null,
    @Json(name = "data_state") val dataState: DataStateDto? = null,
)

@JsonClass(generateAdapter = true)
data class ChartPointDto(
    @Json(name = "t") val t: Long? = null,
    @Json(name = "o") val o: Double? = null,
    @Json(name = "h") val h: Double? = null,
    @Json(name = "l") val l: Double? = null,
    @Json(name = "c") val c: Double? = null,
    @Json(name = "v") val v: Double? = null,
)

@JsonClass(generateAdapter = true)
data class ChartResponseDto(
    @Json(name = "symbol") val symbol: String? = null,
    @Json(name = "label") val label: String? = null,
    @Json(name = "range") val range: String? = null,
    @Json(name = "interval") val interval: String? = null,
    @Json(name = "currency") val currency: String? = null,
    @Json(name = "requested_range") val requestedRange: String? = null,
    @Json(name = "note") val note: String? = null,
    @Json(name = "points") val points: List<ChartPointDto>? = null,
    @Json(name = "data_state") val dataState: DataStateDto? = null,
)

@JsonClass(generateAdapter = true)
data class HistoryPointDto(
    @Json(name = "d") val d: String? = null,
    @Json(name = "c") val c: Double? = null,
    @Json(name = "h") val h: Double? = null,
    @Json(name = "l") val l: Double? = null,
)

@JsonClass(generateAdapter = true)
data class RangeBoundsDto(
    @Json(name = "low") val low: Double? = null,
    @Json(name = "high") val high: Double? = null,
)

@JsonClass(generateAdapter = true)
data class HistoryRangesDto(
    @Json(name = "day") val day: RangeBoundsDto? = null,
    @Json(name = "week") val week: RangeBoundsDto? = null,
    @Json(name = "month") val month: RangeBoundsDto? = null,
    @Json(name = "year") val year: RangeBoundsDto? = null,
)

@JsonClass(generateAdapter = true)
data class HistoryResponseDto(
    @Json(name = "points") val points: List<HistoryPointDto>? = null,
    @Json(name = "high_52w") val high52w: Double? = null,
    @Json(name = "low_52w") val low52w: Double? = null,
    @Json(name = "ranges") val ranges: HistoryRangesDto? = null,
    @Json(name = "return_1y_pct") val return1yPct: Double? = null,
    @Json(name = "return_ytd_pct") val returnYtdPct: Double? = null,
    @Json(name = "first_party_from") val firstPartyFrom: String? = null,
    @Json(name = "updated_at") val updatedAt: String? = null,
    @Json(name = "data_state") val dataState: DataStateDto? = null,
)
