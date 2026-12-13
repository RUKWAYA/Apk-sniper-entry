const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_trader_01";
const BOB_UID = "bob_trader_02";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validTradingAccountPayload(userId, overrides = {}) {
  const past = new Date(Date.now() - 5000);
  return {
    userId,
    platform: "MT5",
    brokerName: "IC Markets",
    brokerServer: "ICMarketsSC-Demo",
    accountLogin: "51029384",
    requestedMode: "DEMO",
    detectedAccountType: "UNKNOWN",
    realModeConfirmed: false,
    eaConfirmedConnected: false,
    eaStatus: "AWAITING_EA",
    accountCurrency: "USD",
    balance: 0,
    equity: 0,
    freeMargin: 0,
    dailyPnl: 0,
    monthlyPnl: 0,
    drawdownPercent: 0,
    autoTradingEnabled: false,
    riskLimitHalted: false,
    lotSize: 0.05,
    maxOpenPositions: 2,
    stopLossMode: "PIPS",
    stopLossPips: 30,
    stopLossPriceDistance: 5,
    takeProfitPips: 60,
    requireStopLoss: true,
    trailingEnabled: true,
    trailingActivationPips: 15,
    trailingDistancePips: 12,
    trailingStepPips: 3,
    breakEvenEnabled: true,
    breakEvenTriggerPips: 12,
    breakEvenLockPips: 2,
    profitLockEnabled: true,
    profitLockTriggerUsd: 25,
    profitLockPercent: 50,
    partialCloseEnabled: false,
    partialCloseTriggerPips: 25,
    partialClosePercent: 50,
    maxDailyLossPercent: 3.0,
    maxDrawdownPercent: 10.0,
    bridgeUrl: "https://us-central1-gen-lang-client-0405371355.cloudfunctions.net/eaBridge",
    pairingTokenHash: "sha256_9f86d081884c7d659a2feaa0c55ad015",
    credentialFingerprint: "fp_a1b2c3d4e5f60718",
    allowedSymbols: ["XAUUSD", "BTCUSD"],
    createdAt: past,
    updatedAt: past,
    ...overrides,
  };
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated user: cannot read or write any trading data", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("tradingAccounts").get());
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("tradingAccounts")
      .doc("acc_1")
      .set(validTradingAccountPayload(ALICE_UID))
  );
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("tradeSignals").get());
});

test("Authenticated owner: valid account creation, protection updates, mode confirmation & disconnect succeed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const accRef = aliceDb.collection("users").doc(ALICE_UID).collection("tradingAccounts").doc("acc_mt5_1");

  await assertSucceeds(accRef.set(validTradingAccountPayload(ALICE_UID)));

  // Action 1: Update risk & auto trading parameters
  await assertSucceeds(
    accRef.update({
      autoTradingEnabled: true,
      lotSize: 0.1,
      trailingEnabled: true,
      trailingActivationPips: 20,
      trailingDistancePips: 10,
      trailingStepPips: 2,
      breakEvenEnabled: true,
      maxDailyLossPercent: 2.5,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Action 2: Switch to REAL mode WITH explicit confirmation
  await assertSucceeds(
    accRef.update({
      requestedMode: "REAL",
      realModeConfirmed: true,
      autoTradingEnabled: false,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Action 3: Disconnect clears EA confirmation & disables auto trading
  await assertSucceeds(
    accRef.update({
      eaConfirmedConnected: false,
      eaStatus: "DISCONNECTED",
      autoTradingEnabled: false,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Security bounds: blocks forging EA connection, unconfirmed REAL mode, ghost fields, future timestamps & cross-user access", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const accCol = aliceDb.collection("users").doc(ALICE_UID).collection("tradingAccounts");

  // Cannot create account pre-claiming EA is connected
  await assertFails(
    accCol.doc("forged_1").set(validTradingAccountPayload(ALICE_UID, { eaConfirmedConnected: true, eaStatus: "CONNECTED" }))
  );

  // Cannot create account pre-claiming detectedAccountType != UNKNOWN
  await assertFails(
    accCol.doc("forged_2").set(validTradingAccountPayload(ALICE_UID, { detectedAccountType: "REAL" }))
  );

  // Cannot create REAL account without realModeConfirmed == true
  await assertFails(
    accCol.doc("unconfirmed_real").set(validTradingAccountPayload(ALICE_UID, { requestedMode: "REAL", realModeConfirmed: false }))
  );

  // Cannot inject ghost field or @DocumentId 'id'
  await assertFails(
    accCol.doc("ghost_1").set(validTradingAccountPayload(ALICE_UID, { id: "ghost_1" }))
  );
  await assertFails(
    accCol.doc("ghost_2").set(validTradingAccountPayload(ALICE_UID, { isAdmin: true }))
  );

  // Future timestamp rejected
  await assertFails(
    accCol.doc("future_ts").set(validTradingAccountPayload(ALICE_UID, { createdAt: new Date(Date.now() + 60000) }))
  );

  // Create valid account, then verify Bob cannot read or mutate it
  await assertSucceeds(accCol.doc("acc_real_test").set(validTradingAccountPayload(ALICE_UID)));
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("tradingAccounts").doc("acc_real_test").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("tradingAccounts")
      .doc("acc_real_test")
      .update({ autoTradingEnabled: true, updatedAt: new Date(Date.now() - 1000) })
  );

  // Alice cannot forge eaConfirmedConnected = true via update
  await assertFails(
    accCol.doc("acc_real_test").update({
      eaConfirmedConnected: true,
      eaStatus: "CONNECTED",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Alice cannot switch to REAL without realModeConfirmed = true
  await assertFails(
    accCol.doc("acc_real_test").update({
      requestedMode: "REAL",
      realModeConfirmed: false,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Signals, EA commands, and read-only EA position/execution logs enforce strict invariants", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const past = new Date(Date.now() - 4000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("tradingAccounts").doc("acc_1").set(
      validTradingAccountPayload(ALICE_UID)
    )
  );

  // Valid signal create
  const sigRef = aliceDb.collection("users").doc(ALICE_UID).collection("tradeSignals").doc("SIG_XAU_M15_100_BUY");
  await assertSucceeds(
    sigRef.set({
      userId: ALICE_UID,
      signalKey: "SIG_XAU_M15_100_BUY",
      asset: "XAU",
      symbolHint: "XAUUSD",
      timeframe: "M15",
      direction: "BUY",
      signalAction: "STRONG_BUY",
      referencePrice: 2715.4,
      suggestedStopLoss: 2705.0,
      suggestedTakeProfit: 2736.2,
      atr14: 6.9,
      confidenceScore: 0.72,
      status: "PENDING",
      createdAt: past,
      updatedAt: past,
    })
  );

  // Valid CLOSE_ALL command targeting existing account
  const cmdRef = aliceDb.collection("users").doc(ALICE_UID).collection("eaCommands").doc("cmd_1");
  await assertSucceeds(
    cmdRef.set({
      userId: ALICE_UID,
      accountId: "acc_1",
      commandType: "CLOSE_ALL",
      status: "PENDING",
      createdAt: past,
      updatedAt: past,
    })
  );

  // Orphan command for nonexistent account fails
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("eaCommands").doc("cmd_orphan").set({
      userId: ALICE_UID,
      accountId: "nonexistent_acc",
      commandType: "CLOSE_ALL",
      status: "PENDING",
      createdAt: past,
      updatedAt: past,
    })
  );

  // Terminal state locking on command
  await assertSucceeds(
    cmdRef.update({
      status: "ACKED",
      resultMessage: "Closed 2 positions",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    cmdRef.update({
      status: "PENDING",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Client cannot fabricate openPositions or tradeExecutions directly
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("openPositions").doc("pos_1").set({
      userId: ALICE_UID,
      accountId: "acc_1",
      platform: "MT5",
      ticket: "998877",
      symbol: "XAUUSD",
      direction: "BUY",
      lots: 0.1,
      entryPrice: 2710.0,
      currentPrice: 2720.0,
      stopLoss: 2700.0,
      takeProfit: 2740.0,
      floatingProfit: 100.0,
      trailingStatus: "TRAILING",
      partialClosed: false,
      openedAtIso: "2026-12-12T00:00:00Z",
      updatedAt: past,
    })
  );

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("tradeExecutions").doc("exec_1").set({
      userId: ALICE_UID,
      accountId: "acc_1",
      platform: "MT5",
      brokerName: "IC Markets",
      accountMode: "DEMO",
      signalId: "SIG_1",
      ticket: "998877",
      symbol: "XAUUSD",
      direction: "BUY",
      lots: 0.1,
      entryPrice: 2710.0,
      stopLoss: 2700.0,
      takeProfit: 2740.0,
      profitUsd: 50.0,
      status: "CLOSED",
      createdAt: past,
      updatedAt: past,
    })
  );

  // Client CAN read their own openPositions & tradeExecutions
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("openPositions").get());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("tradeExecutions").get());
});
