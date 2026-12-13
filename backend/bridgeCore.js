const crypto = require("node:crypto");

const SAFE_ID_REGEX = /^[a-zA-Z0-9_-]{1,128}$/;

function isValidId(value) {
  return typeof value === "string" && SAFE_ID_REGEX.test(value);
}

function hashEaToken(rawToken) {
  if (typeof rawToken !== "string" || rawToken.length < 16) return "";
  const digest = crypto.createHash("sha256").update(rawToken, "utf8").digest("hex");
  return `sha256_${digest}`;
}

function verifyEaToken(rawToken, storedHash) {
  if (typeof rawToken !== "string" || typeof storedHash !== "string") return false;
  const computed = hashEaToken(rawToken);
  if (!computed || computed.length !== storedHash.length) return false;
  return crypto.timingSafeEqual(Buffer.from(computed, "utf8"), Buffer.from(storedHash, "utf8"));
}

function sanitizeFiniteNumber(val, fallback = 0) {
  return typeof val === "number" && Number.isFinite(val) ? val : fallback;
}

function sanitizeString(val, maxLen = 120, fallback = "") {
  if (typeof val !== "string") return fallback;
  return val.trim().slice(0, maxLen);
}

function evaluateRiskLimitBreach(accountData, heartbeat) {
  const balance = Math.max(0, sanitizeFiniteNumber(heartbeat.balance, accountData.balance || 0));
  const equity = Math.max(0, sanitizeFiniteNumber(heartbeat.equity, accountData.equity || 0));
  const dailyPnl = sanitizeFiniteNumber(heartbeat.dailyPnl, 0);
  const drawdownPct = Math.max(0, sanitizeFiniteNumber(heartbeat.drawdownPercent, 0));

  const maxDailyLossPct = Math.max(0.1, sanitizeFiniteNumber(accountData.maxDailyLossPercent, 3.0));
  const maxDrawdownPct = Math.max(0.1, sanitizeFiniteNumber(accountData.maxDrawdownPercent, 10.0));

  if (balance > 0 && dailyPnl < 0) {
    const realizedLossPct = (Math.abs(dailyPnl) / balance) * 100.0;
    if (realizedLossPct >= maxDailyLossPct) {
      return {
        halted: true,
        reason: `Daily loss ${realizedLossPct.toFixed(2)}% reached ${maxDailyLossPct.toFixed(2)}% limit`,
      };
    }
  }

  if (drawdownPct >= maxDrawdownPct) {
    return {
      halted: true,
      reason: `Drawdown ${drawdownPct.toFixed(2)}% reached ${maxDrawdownPct.toFixed(2)}% limit`,
    };
  }

  if (balance > 0 && equity < balance) {
    const floatingLossPct = ((balance - equity) / balance) * 100.0;
    if (floatingLossPct >= maxDrawdownPct) {
      return {
        halted: true,
        reason: `Floating equity loss ${floatingLossPct.toFixed(2)}% reached ${maxDrawdownPct.toFixed(2)}% limit`,
      };
    }
  }

  return { halted: false, reason: null };
}

function buildHeartbeatConfigResponse(accountData, pendingSignal, pendingCommand) {
  return {
    ok: true,
    eaConfirmedConnected: true,
    autoTradingEnabled: Boolean(accountData.autoTradingEnabled) && !Boolean(accountData.riskLimitHalted),
    requestedMode: accountData.requestedMode === "REAL" ? "REAL" : "DEMO",
    realModeConfirmed: Boolean(accountData.realModeConfirmed),
    riskLimitHalted: Boolean(accountData.riskLimitHalted),
    lotSize: sanitizeFiniteNumber(accountData.lotSize, 0.01),
    maxOpenPositions: Math.max(1, Math.min(50, Math.trunc(sanitizeFiniteNumber(accountData.maxOpenPositions, 2)))),
    stopLossMode: ["PIPS", "PRICE", "ATR"].includes(accountData.stopLossMode) ? accountData.stopLossMode : "PIPS",
    stopLossPips: sanitizeFiniteNumber(accountData.stopLossPips, 30),
    stopLossPriceDistance: sanitizeFiniteNumber(accountData.stopLossPriceDistance, 5),
    takeProfitPips: sanitizeFiniteNumber(accountData.takeProfitPips, 60),
    requireStopLoss: accountData.requireStopLoss !== false,
    trailingEnabled: accountData.trailingEnabled !== false,
    trailingActivationPips: sanitizeFiniteNumber(accountData.trailingActivationPips, 15),
    trailingDistancePips: sanitizeFiniteNumber(accountData.trailingDistancePips, 12),
    trailingStepPips: sanitizeFiniteNumber(accountData.trailingStepPips, 3),
    breakEvenEnabled: accountData.breakEvenEnabled !== false,
    breakEvenTriggerPips: sanitizeFiniteNumber(accountData.breakEvenTriggerPips, 12),
    breakEvenLockPips: sanitizeFiniteNumber(accountData.breakEvenLockPips, 2),
    profitLockEnabled: accountData.profitLockEnabled !== false,
    profitLockTriggerUsd: sanitizeFiniteNumber(accountData.profitLockTriggerUsd, 25),
    profitLockPercent: sanitizeFiniteNumber(accountData.profitLockPercent, 50),
    partialCloseEnabled: Boolean(accountData.partialCloseEnabled),
    partialCloseTriggerPips: sanitizeFiniteNumber(accountData.partialCloseTriggerPips, 25),
    partialClosePercent: sanitizeFiniteNumber(accountData.partialClosePercent, 50),
    maxDailyLossPercent: sanitizeFiniteNumber(accountData.maxDailyLossPercent, 3),
    maxDrawdownPercent: sanitizeFiniteNumber(accountData.maxDrawdownPercent, 10),
    pendingSignalId: pendingSignal ? pendingSignal.id : "",
    pendingSignalDirection: pendingSignal ? pendingSignal.direction : "",
    pendingSignalSymbol: pendingSignal ? pendingSignal.symbolHint : "",
    pendingSignalSl: pendingSignal && pendingSignal.suggestedStopLoss ? pendingSignal.suggestedStopLoss : 0,
    pendingSignalTp: pendingSignal && pendingSignal.suggestedTakeProfit ? pendingSignal.suggestedTakeProfit : 0,
    pendingCommandId: pendingCommand ? pendingCommand.id : "",
    pendingCommandType: pendingCommand ? pendingCommand.commandType : "",
  };
}

module.exports = {
  isValidId,
  hashEaToken,
  verifyEaToken,
  sanitizeFiniteNumber,
  sanitizeString,
  evaluateRiskLimitBreach,
  buildHeartbeatConfigResponse,
};
