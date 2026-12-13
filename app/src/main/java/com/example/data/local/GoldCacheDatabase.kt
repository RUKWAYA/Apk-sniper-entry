package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(
    tableName = "candles",
    primaryKeys = ["storageKey", "timestampSec"],
    indices = [Index(value = ["storageKey", "timestampSec"])],
)
data class CandleEntity(
    val storageKey: String,
    val timestampSec: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Double,
)

@Entity(tableName = "timeframe_meta")
data class TimeframeMetaEntity(
    @PrimaryKey val storageKey: String,
    val servedRange: String?,
    val servedInterval: String?,
    val status: String,
    val asOfIso: String?,
    val source: String?,
    val ageSeconds: Long?,
    val note: String?,
    val fetchedAtMillis: Long,
)

@Entity(tableName = "spot_quote")
data class SpotQuoteEntity(
    @PrimaryKey val id: Int = 0,
    val priceUsdOz: Double,
    val perGramUsd: Double?,
    val perKgUsd: Double?,
    val silverUsdOz: Double?,
    val goldSilverRatio: Double?,
    val xautUsd: Double?,
    val paxgUsd: Double?,
    val btcUsd: Double?,
    val btcGoldOz: Double?,
    val btcGoldKg: Double?,
    val btcMarketCapUsd: Double?,
    val goldMarketCapUsd: Double?,
    val btcVsGoldMcapPct: Double?,
    val bitcoinGoldParityUsd: Double?,
    val gbpUsd: Double? = null,
    val gbpJpy: Double? = null,
    val eurUsd: Double? = null,
    val updatedAtIso: String?,
    val priceAsOfIso: String?,
    val status: String,
    val asOfIso: String?,
    val source: String?,
    val ageSeconds: Long?,
    val fetchedAtMillis: Long,
)

@Entity(tableName = "daily_history")
data class DailyHistoryEntity(
    @PrimaryKey val dateIso: String,
    val close: Double,
    val high: Double,
    val low: Double,
)

@Entity(tableName = "history_meta")
data class HistoryMetaEntity(
    @PrimaryKey val id: Int = 0,
    val high52w: Double?,
    val low52w: Double?,
    val dayLow: Double?,
    val dayHigh: Double?,
    val weekLow: Double?,
    val weekHigh: Double?,
    val monthLow: Double?,
    val monthHigh: Double?,
    val yearLow: Double?,
    val yearHigh: Double?,
    val apiReturn1yPct: Double?,
    val apiReturnYtdPct: Double?,
    val firstPartyFrom: String?,
    val updatedAtIso: String?,
    val status: String,
    val asOfIso: String?,
    val source: String?,
    val ageSeconds: Long?,
    val fetchedAtMillis: Long,
)

@Dao
interface GoldCacheDao {

    @Query("SELECT * FROM candles WHERE storageKey = :storageKey ORDER BY timestampSec ASC")
    fun observeCandles(storageKey: String): Flow<List<CandleEntity>>

    @Query("SELECT * FROM timeframe_meta WHERE storageKey = :storageKey LIMIT 1")
    fun observeTimeframeMeta(storageKey: String): Flow<TimeframeMetaEntity?>

    @Query("SELECT * FROM timeframe_meta WHERE storageKey = :storageKey LIMIT 1")
    suspend fun getTimeframeMeta(storageKey: String): TimeframeMetaEntity?

    @Query("SELECT COUNT(*) FROM candles WHERE storageKey = :storageKey")
    suspend fun countCandles(storageKey: String): Int

    @Query("DELETE FROM candles WHERE storageKey = :storageKey")
    suspend fun clearCandles(storageKey: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCandles(candles: List<CandleEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTimeframeMeta(meta: TimeframeMetaEntity)

    @Transaction
    suspend fun replaceSeries(
        storageKey: String,
        candles: List<CandleEntity>,
        meta: TimeframeMetaEntity,
    ) {
        clearCandles(storageKey)
        insertCandles(candles)
        upsertTimeframeMeta(meta)
    }

    @Query("SELECT * FROM spot_quote WHERE id = 0 LIMIT 1")
    fun observeSpotQuote(): Flow<SpotQuoteEntity?>

    @Query("SELECT * FROM spot_quote WHERE id = 0 LIMIT 1")
    suspend fun getSpotQuote(): SpotQuoteEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSpotQuote(entity: SpotQuoteEntity)

    @Query("SELECT * FROM daily_history ORDER BY dateIso ASC")
    fun observeDailyHistory(): Flow<List<DailyHistoryEntity>>

    @Query("SELECT * FROM history_meta WHERE id = 0 LIMIT 1")
    fun observeHistoryMeta(): Flow<HistoryMetaEntity?>

    @Query("SELECT * FROM history_meta WHERE id = 0 LIMIT 1")
    suspend fun getHistoryMeta(): HistoryMetaEntity?

    @Query("DELETE FROM daily_history")
    suspend fun clearDailyHistory()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDailyHistory(points: List<DailyHistoryEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertHistoryMeta(meta: HistoryMetaEntity)

    @Transaction
    suspend fun replaceHistory(
        points: List<DailyHistoryEntity>,
        meta: HistoryMetaEntity,
    ) {
        clearDailyHistory()
        insertDailyHistory(points)
        upsertHistoryMeta(meta)
    }
}

@Database(
    entities = [
        CandleEntity::class,
        TimeframeMetaEntity::class,
        SpotQuoteEntity::class,
        DailyHistoryEntity::class,
        HistoryMetaEntity::class,
        LocalTradingAccountEntity::class,
        LocalTradeSignalEntity::class,
        LocalEaCommandEntity::class,
    ],
    version = 4,
    exportSchema = false,
)
abstract class GoldCacheDatabase : RoomDatabase() {
    abstract fun goldCacheDao(): GoldCacheDao
    abstract fun autoTradeLocalDao(): AutoTradeLocalDao

    companion object {
        @Volatile
        private var instance: GoldCacheDatabase? = null

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE spot_quote ADD COLUMN gbpUsd REAL")
                db.execSQL("ALTER TABLE spot_quote ADD COLUMN gbpJpy REAL")
                db.execSQL("ALTER TABLE spot_quote ADD COLUMN eurUsd REAL")
            }
        }

        fun getInstance(context: Context): GoldCacheDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    GoldCacheDatabase::class.java,
                    "igicwacoinfx_gold_cache.db",
                )
                    .addMigrations(MIGRATION_3_4)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { instance = it }
            }
    }
}
