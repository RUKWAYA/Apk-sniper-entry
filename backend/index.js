const { onRequest } = require("firebase-functions/v2/https");
const admin = require("firebase-admin");
const { getFirestore, FieldValue } = require("firebase-admin/firestore");
const {
  isValidId,
  verifyEaToken,
  sanitizeFiniteNumber,
  sanitizeString,
  evaluateRiskLimitBreach,
  buildHeartbeatConfigResponse,
} = require("./bridgeCore");

const DATABASE_ID =
  process.env.FIRESTORE_DATABASE_ID ||
  "ai-studio-android-igicwaco-83b39eb2-dae2-4332-9c96-edf68a87e51e";

if (admin.apps.length === 0) {
  admin.initializeApp();
}

const db = getFirestore(admin.app(), DATABASE_ID);

async function authenticateEaRequest(req) {
  const token = req.get("X-EA-Token") || "";
  const body = req.body && typeof req.body === "object" ? req.body : {};
  const userId = sanitizeString(body.userId, 128);
  const accountId = sanitizeString(body.accountId, 128);

  if (!isValidId(userId) || !isValidId(accountId) || !token) {
    return { ok: false, status: 401, error: "Missing or invalid EA credentials" };
  }

  const accountRef = db.collection("users").doc(userId).collection("tradingAccounts").doc(accountId);
  const snap = await accountRef.get();
  if (!snap.exists) {
    return { ok: false, status: 404, error: "Trading account not found" };
  }

  const accountData = snap.data();
  if (!verifyEaToken(token, accountData.pairingTokenHash)) {
    return { ok: false, status: 403, error: "Invalid EA pairing token" };
  }

  return { ok: true, userId, accountId, accountRef, accountData, body };
}

async function handleHeartbeat(auth) {
  const { userId, accountId, accountRef, accountData, body } = auth;
  const platform = body.platform === "MT4" ? "MT4" : "MT5";
  const detectedAccountType = body.detectedAccountType === "REAL" ? "REAL" : "DEMO";

  const riskCheck = evaluateRiskLimitBreach(accountData, body);
  const effectiveHalted = Boolean(accountData.riskLimitHalted) || riskCheck.halted;

  const accountUpdates = {
    platform,
    brokerName: sanitizeString(body.brokerName, 60, accountData.brokerName || "Broker"),
    brokerServer: sanitizeString(body.brokerServer, 80, accountData.brokerServer || ""),
    accountLogin: sanitizeString(body.accountLogin, 32, accountData.accountLogin || ""),
    detectedAccountType,
    eaConfirmedConnected: true,
    eaStatus: "CONNECTED",
    eaErrorMessage: null,
    eaTerminalBuild: sanitizeString(body.terminalBuild, 64, ""),
    accountCurrency: sanitizeString(body.accountCurrency, 12, "USD"),
    balance: Math.max(0, sanitizeFiniteNumber(body.balance, accountData.balance || 0)),
    equity: Math.max(0, sanitizeFiniteNumber(body.equity, accountData.equity || 0)),
    freeMargin: Math.max(0, sanitizeFiniteNumber(body.freeMargin, accountData.freeMargin || 0)),
    dailyPnl: sanitizeFiniteNumber(body.dailyPnl, 0),
    monthlyPnl: sanitizeFiniteNumber(body.monthlyPnl, 0),
    drawdownPercent: Math.max(0, Math.min(100, sanitizeFiniteNumber(body.drawdownPercent, 0))),
    riskLimitHalted: effectiveHalted,
    riskHaltReason: riskCheck.halted ? riskCheck.reason : accountData.riskHaltReason || null,
    lastHeartbeatAt: FieldValue.serverTimestamp(),
    updatedAt: FieldValue.serverTimestamp(),
  };

  await accountRef.update(accountUpdates);

  // Sync live open positions reported by EA
  const incomingPositions = Array.isArray(body.openPositions) ? body.openPositions.slice(0, 50) : [];
  const positionsCol = db.collection("users").doc(userId).collection("openPositions");
  const existingPosSnap = await positionsCol.where("accountId", "==", accountId).get();

  const batch = db.batch();
  const activeDocIds = new Set();

  for (const pos of incomingPositions) {
    const ticket = sanitizeString(String(pos.ticket || ""), 64);
    if (!ticket) continue;
    const posDocId = `${accountId}_${ticket.replace(/[^a-zA-Z0-9_-]/g, "_")}`;
    activeDocIds.add(posDocId);
    batch.set(positionsCol.doc(posDocId), {
      userId,
      accountId,
      platform,
      ticket,
      symbol: sanitizeString(pos.symbol, 24, "XAUUSD"),
      direction: pos.direction === "SELL" ? "SELL" : "BUY",
      lots: Math.max(0.01, sanitizeFiniteNumber(pos.lots, 0.01)),
      entryPrice: Math.max(0, sanitizeFiniteNumber(pos.entryPrice, 0)),
      currentPrice: Math.max(0, sanitizeFiniteNumber(pos.currentPrice, 0)),
      stopLoss: Math.max(0, sanitizeFiniteNumber(pos.stopLoss, 0)),
      takeProfit: Math.max(0, sanitizeFiniteNumber(pos.takeProfit, 0)),
      floatingProfit: sanitizeFiniteNumber(pos.floatingProfit, 0),
      trailingStatus: ["ARMED", "TRAILING", "BREAKEVEN", "PROFIT_LOCKED", "OFF"].includes(pos.trailingStatus)
        ? pos.trailingStatus
        : "ARMED",
      partialClosed: Boolean(pos.partialClosed),
      openedAtIso: sanitizeString(pos.openedAtIso, 64, new Date().toISOString()),
      updatedAt: FieldValue.serverTimestamp(),
    });
  }

  for (const doc of existingPosSnap.docs) {
    if (!activeDocIds.has(doc.id)) {
      batch.delete(doc.ref);
    }
  }
  await batch.commit();

  // Pull oldest recent active signal not yet executed for THIS specific account
  let pendingSignal = null;
  const sigSnap = await db
    .collection("users")
    .doc(userId)
    .collection("tradeSignals")
    .orderBy("createdAt", "desc")
    .limit(8)
    .get();

  const freshSignalWindowMs = 15 * 60 * 1000;
  for (const doc of sigSnap.docs) {
    const sigData = doc.data();
    if (sigData.status === "EXPIRED") continue;
    const createdMs = sigData.createdAt && typeof sigData.createdAt.toMillis === "function"
      ? sigData.createdAt.toMillis()
      : 0;
    if (createdMs > 0 && Date.now() - createdMs > freshSignalWindowMs) continue;

    const execId = `${doc.id}_${accountId}`;
    const execExists = await db
      .collection("users")
      .doc(userId)
      .collection("tradeExecutions")
      .doc(execId)
      .get();
    if (!execExists.exists) {
      pendingSignal = { id: doc.id, ...sigData };
      break;
    }
  }

  // Pull oldest pending command targeting this account
  let pendingCommand = null;
  const cmdSnap = await db
    .collection("users")
    .doc(userId)
    .collection("eaCommands")
    .where("accountId", "==", accountId)
    .where("status", "==", "PENDING")
    .limit(1)
    .get();

  if (!cmdSnap.empty) {
    const cmdDoc = cmdSnap.docs[0];
    pendingCommand = { id: cmdDoc.id, ...cmdDoc.data() };
  }

  const mergedAccount = { ...accountData, ...accountUpdates };
  return buildHeartbeatConfigResponse(mergedAccount, pendingSignal, pendingCommand);
}

async function handleAckExecution(auth) {
  const { userId, accountId, accountData, body } = auth;
  const signalId = sanitizeString(body.signalId, 128);
  if (!isValidId(signalId)) {
    return { status: 400, payload: { error: "Invalid signalId" } };
  }

  const execId = `${signalId}_${accountId}`;
  const execRef = db.collection("users").doc(userId).collection("tradeExecutions").doc(execId);
  const sigRef = db.collection("users").doc(userId).collection("tradeSignals").doc(signalId);

  const outcome = await db.runTransaction(async (tx) => {
    const existingExec = await tx.get(execRef);
    if (existingExec.exists) {
      return { duplicate: true };
    }

    const status = ["FILLED", "CLOSED", "REJECTED", "DUPLICATE_SKIPPED", "RISK_BLOCKED"].includes(body.status)
      ? body.status
      : "FILLED";

    tx.set(execRef, {
      userId,
      accountId,
      platform: body.platform === "MT4" ? "MT4" : "MT5",
      brokerName: sanitizeString(accountData.brokerName, 60, "Broker"),
      accountMode: accountData.detectedAccountType === "REAL" ? "REAL" : "DEMO",
      signalId,
      ticket: sanitizeString(String(body.ticket || "0"), 64),
      symbol: sanitizeString(body.symbol, 24, "XAUUSD"),
      direction: body.direction === "SELL" ? "SELL" : "BUY",
      lots: Math.max(0.01, sanitizeFiniteNumber(body.lots, 0.01)),
      entryPrice: Math.max(0, sanitizeFiniteNumber(body.entryPrice, 0)),
      closePrice: body.closePrice ? Math.max(0, sanitizeFiniteNumber(body.closePrice, 0)) : null,
      stopLoss: Math.max(0, sanitizeFiniteNumber(body.stopLoss, 0)),
      takeProfit: Math.max(0, sanitizeFiniteNumber(body.takeProfit, 0)),
      profitUsd: sanitizeFiniteNumber(body.profitUsd, 0),
      status,
      note: sanitizeString(body.note, 240, ""),
      closedAtIso: status === "CLOSED" ? new Date().toISOString() : null,
      createdAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp(),
    });

    const sigSnap = await tx.get(sigRef);
    if (sigSnap.exists) {
      tx.update(sigRef, {
        status: status === "FILLED" || status === "CLOSED" ? "EXECUTED" : "SKIPPED",
        updatedAt: FieldValue.serverTimestamp(),
      });
    }

    return { duplicate: false, status };
  });

  return { status: 200, payload: { ok: true, ...outcome } };
}

async function handleCommandAck(auth) {
  const { userId, accountId, body } = auth;
  const commandId = sanitizeString(body.commandId, 128);
  if (!isValidId(commandId)) {
    return { status: 400, payload: { error: "Invalid commandId" } };
  }

  const cmdRef = db.collection("users").doc(userId).collection("eaCommands").doc(commandId);
  const cmdSnap = await cmdRef.get();
  if (!cmdSnap.exists || cmdSnap.data().accountId !== accountId) {
    return { status: 404, payload: { error: "Command not found for account" } };
  }

  await cmdRef.update({
    status: body.status === "FAILED" ? "FAILED" : "ACKED",
    resultMessage: sanitizeString(body.resultMessage, 240, "Executed"),
    updatedAt: FieldValue.serverTimestamp(),
  });

  return { status: 200, payload: { ok: true } };
}

exports.eaBridge = onRequest({ cors: false }, async (req, res) => {
  if (req.method !== "POST") {
    res.status(405).json({ error: "Method Not Allowed" });
    return;
  }

  const auth = await authenticateEaRequest(req);
  if (!auth.ok) {
    res.status(auth.status).json({ error: auth.error });
    return;
  }

  const path = req.path || "/";
  try {
    if (path.endsWith("/api/v1/ea/heartbeat") || path === "/heartbeat") {
      const result = await handleHeartbeat(auth);
      res.status(200).json(result);
      return;
    }
    if (path.endsWith("/api/v1/ea/ack-execution") || path === "/ack-execution") {
      const out = await handleAckExecution(auth);
      res.status(out.status).json(out.payload);
      return;
    }
    if (path.endsWith("/api/v1/ea/command-ack") || path === "/command-ack") {
      const out = await handleCommandAck(auth);
      res.status(out.status).json(out.payload);
      return;
    }
    res.status(404).json({ error: "Unknown EA endpoint" });
  } catch (err) {
    console.error("EA Bridge error:", err);
    res.status(500).json({ error: "Internal server error" });
  }
});

const {
  ALLOWED_IPN_STATUSES,
  verifyNowPaymentsIpnSignature,
  isCreditableNowPaymentsStatus,
  computeExtendedExpiryMillis,
} = require("./ipnCore");

exports.nowPaymentsIpn = onRequest(
  { cors: false, secrets: ["NOWPAYMENTS_IPN_SECRET"] },
  async (req, res) => {
    if (req.method !== "POST") {
      res.status(405).json({ error: "Method Not Allowed" });
      return;
    }

    const ipnSecret = (process.env.NOWPAYMENTS_IPN_SECRET || "").trim();
    if (!ipnSecret) {
      console.error("NOWPAYMENTS_IPN_SECRET is not configured on Firebase Functions");
      res.status(500).json({ error: "IPN secret not configured" });
      return;
    }

    const sigHeader = req.get("x-nowpayments-sig") || "";
    const payload = req.body && typeof req.body === "object" ? req.body : null;
    if (!payload || !verifyNowPaymentsIpnSignature(payload, sigHeader, ipnSecret)) {
      res.status(403).json({ error: "Invalid IPN signature" });
      return;
    }

    const paymentIdRaw = payload.payment_id;
    const paymentId = paymentIdRaw !== undefined && paymentIdRaw !== null
      ? String(paymentIdRaw).trim()
      : "";
    if (!isValidId(paymentId)) {
      res.status(400).json({ error: "Invalid payment_id" });
      return;
    }

    const rawStatus = typeof payload.payment_status === "string"
      ? payload.payment_status.trim().toLowerCase()
      : "waiting";
    const paymentStatus = ALLOWED_IPN_STATUSES.has(rawStatus) ? rawStatus : "waiting";

    const docId = `np_${paymentId}`;
    const payRef = db.collection("nowPayments").doc(docId);

    try {
      const outcome = await db.runTransaction(async (tx) => {
        const paySnap = await tx.get(payRef);
        if (!paySnap.exists) {
          return { found: false };
        }
        const orderData = paySnap.data() || {};
        const userId = typeof orderData.userId === "string" ? orderData.userId : "";
        if (!isValidId(userId)) {
          return { found: false };
        }

        const alreadyCredited = Boolean(orderData.creditedByAdmin);
        const shouldCredit = isCreditableNowPaymentsStatus(paymentStatus) && !alreadyCredited;

        const payUpdates = {
          paymentStatus,
          updatedAt: FieldValue.serverTimestamp(),
        };

        if (shouldCredit) {
          const packageDays = Math.max(1, Math.trunc(Number(orderData.packageDays) || 30));
          const packageName = sanitizeString(orderData.packageName, 60, `Pro ${packageDays} Days`);
          const subRef = db.collection("subscriptions").doc(userId);
          const subSnap = await tx.get(subRef);
          const nowMillis = Date.now();
          const currentExpiry = subSnap.exists ? Number(subSnap.data().expiresAtMillis || 0) : 0;
          const newExpiry = computeExtendedExpiryMillis(currentExpiry, packageDays, nowMillis);

          if (subSnap.exists) {
            tx.update(subRef, {
              planName: packageName,
              status: "ACTIVE",
              expiresAtMillis: newExpiry,
              blockedByAdmin: false,
              adminNote: `Auto-activated via NOWPayments IPN #${paymentId}`,
              lastUpdatedByAdminEmail: "nowpayments-ipn@system",
              updatedAt: FieldValue.serverTimestamp(),
            });
          } else {
            tx.set(subRef, {
              userId,
              email: sanitizeString(orderData.userEmail, 120, ""),
              displayName: sanitizeString((orderData.userEmail || "Trader").split("@")[0], 80, "Trader"),
              planName: packageName,
              status: "ACTIVE",
              trialDaysGranted: 7,
              trialStartedAtMillis: nowMillis,
              expiresAtMillis: newExpiry,
              blockedByAdmin: false,
              adminNote: `Auto-activated via NOWPayments IPN #${paymentId}`,
              lastUpdatedByAdminEmail: "nowpayments-ipn@system",
              createdAt: FieldValue.serverTimestamp(),
              updatedAt: FieldValue.serverTimestamp(),
            });
          }

          payUpdates.creditedByAdmin = true;

          const threadRef = db.collection("chatThreads").doc(userId);
          const threadSnap = await tx.get(threadRef);
          const confirmText = `NOWPayments #${paymentId} confirmed automatically via IPN! +${packageDays} days added to your subscription.`;
          if (threadSnap.exists) {
            const curUnread = Number(threadSnap.data().unreadByUser || 0);
            tx.update(threadRef, {
              lastMessageText: confirmText,
              lastSenderRole: "SYSTEM",
              lastMessageAt: FieldValue.serverTimestamp(),
              unreadByUser: Math.min(999, curUnread + 1),
              updatedAt: FieldValue.serverTimestamp(),
            });
          } else {
            tx.set(threadRef, {
              userId,
              userEmail: sanitizeString(orderData.userEmail, 120, ""),
              userName: sanitizeString((orderData.userEmail || "Trader").split("@")[0], 80, "Trader"),
              lastMessageText: confirmText,
              lastSenderRole: "SYSTEM",
              lastMessageAt: FieldValue.serverTimestamp(),
              unreadByAdmin: 0,
              unreadByUser: 1,
              chatLocked: false,
              createdAt: FieldValue.serverTimestamp(),
              updatedAt: FieldValue.serverTimestamp(),
            });
          }

          const msgId = `msg_ipn_${paymentId}`;
          tx.set(threadRef.collection("messages").doc(msgId), {
            threadId: userId,
            senderId: "nowpayments_ipn",
            senderName: "NOWPayments IPN",
            senderRole: "SYSTEM",
            text: confirmText,
            systemControlTag: `+${packageDays} DAYS (IPN)`,
            createdAt: FieldValue.serverTimestamp(),
          });
        }

        tx.update(payRef, payUpdates);
        return { found: true, credited: shouldCredit, paymentStatus };
      });

      if (!outcome.found) {
        res.status(404).json({ error: "Payment order not found" });
        return;
      }

      res.status(200).json({ ok: true, ...outcome });
    } catch (err) {
      console.error("NOWPayments IPN error:", err);
      res.status(500).json({ error: "Internal server error" });
    }
  }
);

