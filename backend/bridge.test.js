const { test } = require("node:test");
const assert = require("node:assert/strict");
const {
  isValidId,
  hashEaToken,
  verifyEaToken,
  evaluateRiskLimitBreach,
  buildHeartbeatConfigResponse,
} = require("./bridgeCore");

test("EA pairing token hashing and constant-time verification", () => {
  const token = "se_live_token_9876543210abcdef";
  const hash = hashEaToken(token);
  assert.ok(hash.startsWith("sha256_"));
  assert.equal(verifyEaToken(token, hash), true);
  assert.equal(verifyEaToken("se_live_token_wrong_000000000", hash), false);
  assert.equal(verifyEaToken("short", hash), false);
});

test("ID validation blocks path traversal and injection", () => {
  assert.equal(isValidId("acc_mt5_01"), true);
  assert.equal(isValidId("../etc/passwd"), false);
  assert.equal(isValidId("acc$gt"), false);
});

test("Risk limit breach triggers automatic trading halt on daily loss or drawdown", () => {
  const account = {
    balance: 1000,
    equity: 960,
    maxDailyLossPercent: 3.0,
    maxDrawdownPercent: 10.0,
  };
  const breachDaily = evaluateRiskLimitBreach(account, {
    balance: 1000,
    equity: 965,
    dailyPnl: -35,
    drawdownPercent: 3.5,
  });
  assert.equal(breachDaily.halted, true);

  const safeCheck = evaluateRiskLimitBreach(account, {
    balance: 1000,
    equity: 990,
    dailyPnl: -10,
    drawdownPercent: 1.0,
  });
  assert.equal(safeCheck.halted, false);
});

test("Heartbeat response respects risk halt and attaches pending signal and command", () => {
  const res = buildHeartbeatConfigResponse(
    {
      autoTradingEnabled: true,
      riskLimitHalted: true,
      requestedMode: "REAL",
      realModeConfirmed: true,
      lotSize: 0.05,
      maxOpenPositions: 3,
    },
    {
      id: "SIG_XAU_M15_100_BUY",
      direction: "BUY",
      symbolHint: "XAUUSD",
      suggestedStopLoss: 2690,
      suggestedTakeProfit: 2730,
    },
    { id: "cmd_1", commandType: "CLOSE_ALL" }
  );

  assert.equal(res.eaConfirmedConnected, true);
  assert.equal(res.autoTradingEnabled, false); // Halted by riskLimitHalted
  assert.equal(res.pendingSignalId, "SIG_XAU_M15_100_BUY");
  assert.equal(res.pendingCommandType, "CLOSE_ALL");
});
