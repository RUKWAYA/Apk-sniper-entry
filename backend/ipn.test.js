const { test } = require("node:test");
const assert = require("node:assert/strict");
const {
  computeNowPaymentsSig,
  verifyNowPaymentsIpnSignature,
  isCreditableNowPaymentsStatus,
  computeExtendedExpiryMillis,
} = require("./ipnCore");

test("NOWPayments IPN HMAC-SHA512 signature verification sorts keys canonically and rejects tampering", () => {
  const secret = "test_nowpayments_ipn_secret_12345";
  const payload = {
    payment_status: "finished",
    payment_id: 5745459419,
    pay_amount: 29.15,
    order_id: "np_user123_170000",
    price_amount: 29,
  };

  // Regardless of incoming JSON key order, signature matches sorted JSON
  const reorderedPayload = {
    order_id: "np_user123_170000",
    price_amount: 29,
    pay_amount: 29.15,
    payment_id: 5745459419,
    payment_status: "finished",
  };

  const validSig = computeNowPaymentsSig(payload, secret);
  assert.equal(verifyNowPaymentsIpnSignature(reorderedPayload, validSig, secret), true);
  assert.equal(verifyNowPaymentsIpnSignature({ ...reorderedPayload, price_amount: 1 }, validSig, secret), false);
  assert.equal(verifyNowPaymentsIpnSignature(reorderedPayload, "bad_sig", secret), false);
  assert.equal(verifyNowPaymentsIpnSignature(reorderedPayload, validSig, ""), false);
});

test("NOWPayments creditable status and expiry extension enforce idempotent bounds", () => {
  assert.equal(isCreditableNowPaymentsStatus("finished"), true);
  assert.equal(isCreditableNowPaymentsStatus("confirmed"), true);
  assert.equal(isCreditableNowPaymentsStatus("waiting"), false);
  assert.equal(isCreditableNowPaymentsStatus("partially_paid"), false);

  const now = 1_800_000_000_000;
  const dayMs = 24 * 60 * 60 * 1000;
  // Expired user gets +30d from now
  assert.equal(computeExtendedExpiryMillis(now - 5 * dayMs, 30, now), now + 30 * dayMs);
  // Active user with 4 days left gets +30d stacked on top = 34d from now
  assert.equal(computeExtendedExpiryMillis(now + 4 * dayMs, 30, now), now + 34 * dayMs);
});
