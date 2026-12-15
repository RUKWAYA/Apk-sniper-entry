const crypto = require("node:crypto");

const DAY_MILLIS = 24 * 60 * 60 * 1000;

const ALLOWED_IPN_STATUSES = new Set([
  "waiting",
  "confirming",
  "confirmed",
  "sending",
  "partially_paid",
  "finished",
  "failed",
  "refunded",
  "expired",
]);

function sortKeysRecursively(value) {
  if (Array.isArray(value)) {
    return value.map(sortKeysRecursively);
  }
  if (value !== null && typeof value === "object") {
    return Object.keys(value)
      .sort()
      .reduce((acc, key) => {
        acc[key] = sortKeysRecursively(value[key]);
        return acc;
      }, {});
  }
  return value;
}

function computeNowPaymentsSig(payload, ipnSecret) {
  if (!payload || typeof payload !== "object" || typeof ipnSecret !== "string" || !ipnSecret) {
    return "";
  }
  const canonicalJson = JSON.stringify(sortKeysRecursively(payload));
  return crypto
    .createHmac("sha512", ipnSecret)
    .update(canonicalJson, "utf8")
    .digest("hex");
}

function verifyNowPaymentsIpnSignature(payload, signatureHeader, ipnSecret) {
  if (typeof signatureHeader !== "string" || !signatureHeader.trim()) return false;
  const expectedHex = computeNowPaymentsSig(payload, ipnSecret);
  if (!expectedHex) return false;
  const actualHex = signatureHeader.trim().toLowerCase();
  if (expectedHex.length !== actualHex.length) return false;
  return crypto.timingSafeEqual(
    Buffer.from(expectedHex, "utf8"),
    Buffer.from(actualHex, "utf8")
  );
}

function isCreditableNowPaymentsStatus(status) {
  if (typeof status !== "string") return false;
  const normalized = status.trim().toLowerCase();
  return normalized === "finished" || normalized === "confirmed";
}

function computeExtendedExpiryMillis(currentExpiresAtMillis, packageDays, nowMillis) {
  const safeDays = Math.max(1, Math.min(3650, Math.trunc(Number(packageDays) || 0)));
  const current = Number(currentExpiresAtMillis) || 0;
  const base = Math.max(current, nowMillis);
  return base + safeDays * DAY_MILLIS;
}

module.exports = {
  ALLOWED_IPN_STATUSES,
  sortKeysRecursively,
  computeNowPaymentsSig,
  verifyNowPaymentsIpnSignature,
  isCreditableNowPaymentsStatus,
  computeExtendedExpiryMillis,
};
