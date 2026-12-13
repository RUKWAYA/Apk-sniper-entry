package com.example.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import com.example.domain.model.EaCommandRecord
import com.example.domain.model.TradeSignalRecord
import com.example.domain.model.TradingAccount
import com.google.firebase.Timestamp
import kotlinx.coroutines.flow.Flow
import java.util.Date

@Entity(tableName = "local_trading_accounts")
data class LocalTradingAccountEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val platform: String,
    val brokerName: String,
    val brokerServer: String,
    val accountLogin: String,
    val requestedMode: String,
    val detectedAccountType: String,
    val realModeConfirmed: Boolean,
    val eaConfirmedConnected: Boolean,
    val eaStatus: String,
    val eaErrorMessage: String?,
    val eaTerminalBuild: String?,
    val accountCurrency: String,
    val balance: Double,
    val equity: Double,
    val freeMargin: Double,
    val dailyPnl: Double,
    val monthlyPnl: Double,
    val drawdownPercent: Double,
    val autoTradingEnabled: Boolean,
    val riskLimitHalted: Boolean,
    val riskHaltReason: String?,
    val lotSize: Double,
    val maxOpenPositions: Long,
    val stopLossMode: String,
    val stopLossPips: Double,
    val stopLossPriceDistance: Double,
    val takeProfitPips: Double,
    val requireStopLoss: Boolean,
    val trailingEnabled: Boolean,
    val trailingActivationPips: Double,
    val trailingDistancePips: Double,
    val trailingStepPips: Double,
    val breakEvenEnabled: Boolean,
    val breakEvenTriggerPips: Double,
    val breakEvenLockPips: Double,
    val profitLockEnabled: Boolean,
    val profitLockTriggerUsd: Double,
    val profitLockPercent: Double,
    val partialCloseEnabled: Boolean,
    val partialCloseTriggerPips: Double,
    val partialClosePercent: Double,
    val maxDailyLossPercent: Double,
    val maxDrawdownPercent: Double,
    val bridgeUrl: String,
    val pairingTokenHash: String,
    val credentialFingerprint: String,
    val allowedSymbolsCsv: String,
    val lastHeartbeatAtMillis: Long?,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
) {
    fun toDomain(): TradingAccount = TradingAccount(
        id = id,
        userId = userId,
        platform = platform,
        brokerName = brokerName,
        brokerServer = brokerServer,
        accountLogin = accountLogin,
        requestedMode = requestedMode,
        detectedAccountType = detectedAccountType,
        realModeConfirmed = realModeConfirmed,
        eaConfirmedConnected = eaConfirmedConnected,
        eaStatus = eaStatus,
        eaErrorMessage = eaErrorMessage,
        eaTerminalBuild = eaTerminalBuild,
        accountCurrency = accountCurrency,
        balance = balance,
        equity = equity,
        freeMargin = freeMargin,
        dailyPnl = dailyPnl,
        monthlyPnl = monthlyPnl,
        drawdownPercent = drawdownPercent,
        autoTradingEnabled = autoTradingEnabled,
        riskLimitHalted = riskLimitHalted,
        riskHaltReason = riskHaltReason,
        lotSize = lotSize,
        maxOpenPositions = maxOpenPositions,
        stopLossMode = stopLossMode,
        stopLossPips = stopLossPips,
        stopLossPriceDistance = stopLossPriceDistance,
        takeProfitPips = takeProfitPips,
        requireStopLoss = requireStopLoss,
        trailingEnabled = trailingEnabled,
        trailingActivationPips = trailingActivationPips,
        trailingDistancePips = trailingDistancePips,
        trailingStepPips = trailingStepPips,
        breakEvenEnabled = breakEvenEnabled,
        breakEvenTriggerPips = breakEvenTriggerPips,
        breakEvenLockPips = breakEvenLockPips,
        profitLockEnabled = profitLockEnabled,
        profitLockTriggerUsd = profitLockTriggerUsd,
        profitLockPercent = profitLockPercent,
        partialCloseEnabled = partialCloseEnabled,
        partialCloseTriggerPips = partialCloseTriggerPips,
        partialClosePercent = partialClosePercent,
        maxDailyLossPercent = maxDailyLossPercent,
        maxDrawdownPercent = maxDrawdownPercent,
        bridgeUrl = bridgeUrl,
        pairingTokenHash = pairingTokenHash,
        credentialFingerprint = credentialFingerprint,
        allowedSymbols = allowedSymbolsCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() },
        lastHeartbeatAt = lastHeartbeatAtMillis?.let { Timestamp(Date(it)) },
        createdAt = Timestamp(Date(createdAtMillis)),
        updatedAt = Timestamp(Date(updatedAtMillis)),
    )
}

@Entity(tableName = "local_trade_signals")
data class LocalTradeSignalEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val signalKey: String,
    val asset: String,
    val symbolHint: String,
    val timeframe: String,
    val direction: String,
    val signalAction: String,
    val referencePrice: Double,
    val suggestedStopLoss: Double?,
    val suggestedTakeProfit: Double?,
    val atr14: Double?,
    val confidenceScore: Double,
    val status: String,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
) {
    fun toDomain(): TradeSignalRecord = TradeSignalRecord(
        id = id,
        userId = userId,
        signalKey = signalKey,
        asset = asset,
        symbolHint = symbolHint,
        timeframe = timeframe,
        direction = direction,
        signalAction = signalAction,
        referencePrice = referencePrice,
        suggestedStopLoss = suggestedStopLoss,
        suggestedTakeProfit = suggestedTakeProfit,
        atr14 = atr14,
        confidenceScore = confidenceScore,
        status = status,
        createdAt = Timestamp(Date(createdAtMillis)),
        updatedAt = Timestamp(Date(updatedAtMillis)),
    )
}

@Entity(tableName = "local_ea_commands")
data class LocalEaCommandEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val accountId: String,
    val commandType: String,
    val status: String,
    val resultMessage: String?,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
) {
    fun toDomain(): EaCommandRecord = EaCommandRecord(
        id = id,
        userId = userId,
        accountId = accountId,
        commandType = commandType,
        status = status,
        resultMessage = resultMessage,
        createdAt = Timestamp(Date(createdAtMillis)),
        updatedAt = Timestamp(Date(updatedAtMillis)),
    )
}

@Dao
interface AutoTradeLocalDao {
    @Query("SELECT * FROM local_trading_accounts ORDER BY createdAtMillis ASC")
    fun observeAccounts(): Flow<List<LocalTradingAccountEntity>>

    @Query("SELECT * FROM local_trading_accounts ORDER BY createdAtMillis ASC")
    suspend fun getAllAccounts(): List<LocalTradingAccountEntity>

    @Query("SELECT * FROM local_trading_accounts WHERE id = :accountId LIMIT 1")
    suspend fun getAccountById(accountId: String): LocalTradingAccountEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAccount(account: LocalTradingAccountEntity)

    @Query("DELETE FROM local_trading_accounts WHERE id = :accountId")
    suspend fun deleteAccountById(accountId: String)

    @Query("SELECT * FROM local_trade_signals ORDER BY createdAtMillis DESC LIMIT 20")
    fun observeSignals(): Flow<List<LocalTradeSignalEntity>>

    @Query("SELECT * FROM local_trade_signals WHERE id = :signalId LIMIT 1")
    suspend fun getSignalById(signalId: String): LocalTradeSignalEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSignal(signal: LocalTradeSignalEntity)

    @Query("SELECT * FROM local_ea_commands ORDER BY createdAtMillis DESC LIMIT 10")
    fun observeCommands(): Flow<List<LocalEaCommandEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCommand(command: LocalEaCommandEntity)
}
