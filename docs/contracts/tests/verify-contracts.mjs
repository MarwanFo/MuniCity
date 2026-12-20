import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import Ajv2020 from 'ajv/dist/2020.js';
import addFormats from 'ajv-formats';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const contractsDir = path.resolve(__dirname, '..');

function readJson(relativePath) {
  return JSON.parse(fs.readFileSync(path.join(contractsDir, relativePath), 'utf8'));
}

const eventsSchema = readJson('events-v1.schema.json');
const b02Schema = readJson('b02-contracts.schema.json');

const ajv = new Ajv2020({ allErrors: true, strict: false });
addFormats(ajv);
ajv.addSchema(eventsSchema, 'events-v1.schema.json');
ajv.addSchema(b02Schema, 'b02-contracts.schema.json');

const validateEvent = ajv.getSchema('events-v1.schema.json');
const validateIdentityClaims = ajv.compile({ $ref: 'b02-contracts.schema.json#/$defs/identityClaims' });
const validateEligibility = ajv.compile({ $ref: 'b02-contracts.schema.json#/$defs/eligibilityResponse' });
const validatePaymentRequest = ajv.compile({ $ref: 'b02-contracts.schema.json#/$defs/paymentRequest' });
const validatePaymentResponse = ajv.compile({ $ref: 'b02-contracts.schema.json#/$defs/paymentResponse' });
const validateApiError = ajv.compile({ $ref: 'b02-contracts.schema.json#/$defs/apiError' });

function assertValid(validator, value, label) {
  const ok = validator(value);
  assert.equal(ok, true, `${label} failed schema validation:\n${ajv.errorsText(validator.errors)}`);
}

function assertInvalid(validator, value, label) {
  const ok = validator(value);
  assert.equal(ok, false, `${label} was expected to fail schema validation, but passed`);
}

test('A02 valid event examples validate against events-v1.schema.json (Ajv 2020)', () => {
  const booked = readJson('examples/appointment-booked.json');
  assertValid(validateEvent, booked, 'appointment-booked.json');
  assert.equal(booked.appointmentId, 'rdv-17');

  const cancelled = readJson('examples/appointment-cancelled.json');
  assertValid(validateEvent, cancelled, 'appointment-cancelled.json');
  assert.equal(cancelled.reasonCode, 'UNCONFIRMED');

  const decision = readJson('examples/decision-issued.json');
  assertValid(validateEvent, decision, 'decision-issued.json');
  assert.equal(decision.applicationId, 'dem-54');
  assert.equal(decision.outcome, 'APPROVED');
});

test('A02 invalid event payloads are rejected by events-v1.schema.json (Ajv 2020)', () => {
  const cancelledMissingReason = readJson('examples/appointment-cancelled.json');
  delete cancelledMissingReason.reasonCode;
  assertInvalid(validateEvent, cancelledMissingReason, 'cancelled without reasonCode');

  const decisionInvalidOutcome = readJson('examples/decision-issued.json');
  decisionInvalidOutcome.outcome = 'PENDING';
  assertInvalid(validateEvent, decisionInvalidOutcome, 'decision with PENDING outcome');

  const decisionExtraField = readJson('examples/decision-issued.json');
  decisionExtraField.cin = 'AB123456';
  assertInvalid(validateEvent, decisionExtraField, 'decision with extra cin field');
});

test('B02 valid contract examples validate against b02-contracts.schema.json (Ajv 2020)', () => {
  assertValid(validateIdentityClaims, readJson('examples/b02/identity-claims.json'), 'identity-claims.json');
  assertValid(validateEligibility, readJson('examples/b02/eligibility-eligible.json'), 'eligibility-eligible.json');
  assertValid(validateEligibility, readJson('examples/b02/eligibility-ineligible.json'), 'eligibility-ineligible.json');
  assertValid(validatePaymentRequest, readJson('examples/b02/payment-request.json'), 'payment-request.json');
  assertValid(validatePaymentResponse, readJson('examples/b02/payment-response.json'), 'payment-response.json');
  assertValid(validatePaymentResponse, readJson('examples/b02/payment-pending-registry.json'), 'payment-pending-registry.json');

  for (const errFile of ['error-401.json', 'error-403.json', 'error-409.json', 'error-503.json']) {
    assertValid(validateApiError, readJson(`examples/b02/${errFile}`), errFile);
  }
});

test('B02 all 7 aligned Keycloak roles are accepted', () => {
  const roles = [
    'CITOYEN',
    'AGENT_GUICHET',
    'INSTRUCTEUR',
    'RESPONSABLE_SERVICE',
    'REGISSEUR',
    'TECHNICIEN_VOIRIE',
    'ADMIN',
  ];
  for (const role of roles) {
    const claims = readJson('examples/b02/identity-claims.json');
    claims.realm_access.roles = [role];
    assertValid(validateIdentityClaims, claims, `role ${role}`);
  }
});

test('B02 negative tests: roles, eligibility consistency, PAID and non-PAID rules, and maximum constraints', () => {
  // Invalid / legacy roles
  for (const badRole of ['ADMIN_FISCAL', 'ADMIN_TECHNIQUE', 'SUPERUSER']) {
    const badClaims = readJson('examples/b02/identity-claims.json');
    badClaims.realm_access.roles = [badRole];
    assertInvalid(validateIdentityClaims, badClaims, `invalid role ${badRole}`);
  }

  // Inconsistent eligibility responses
  assertInvalid(validateEligibility, {
    citizenId: 'cit-42',
    eligible: true,
    reason: 'UNPAID_TAX_NOTICE',
    checkedAt: '2026-10-08T10:15:00+01:00',
  }, 'eligible=true with UNPAID_TAX_NOTICE');

  assertInvalid(validateEligibility, {
    citizenId: 'cit-42',
    eligible: false,
    reason: 'CLEAR',
    checkedAt: '2026-10-08T10:15:00+01:00',
  }, 'eligible=false with CLEAR');

  // PAID payment without receiptNumber or paidAt
  const paidWithoutReceipt = readJson('examples/b02/payment-response.json');
  paidWithoutReceipt.receiptNumber = null;
  assertInvalid(validatePaymentResponse, paidWithoutReceipt, 'PAID without receiptNumber');

  const paidBlankReceipt = readJson('examples/b02/payment-response.json');
  paidBlankReceipt.receiptNumber = '   ';
  assertInvalid(validatePaymentResponse, paidBlankReceipt, 'PAID with blank receiptNumber');

  const paidWithoutDate = readJson('examples/b02/payment-response.json');
  paidWithoutDate.paidAt = null;
  assertInvalid(validatePaymentResponse, paidWithoutDate, 'PAID without paidAt');

  // Regression: non-PAID statuses must enforce receiptNumber === null and paidAt === null
  for (const nonPaidStatus of ['PENDING', 'EN_ATTENTE_REGISTRE_NATIONAL', 'FAILED', 'REFUNDED']) {
    const withReceipt = readJson('examples/b02/payment-pending-registry.json');
    withReceipt.status = nonPaidStatus;
    withReceipt.receiptNumber = 'QUIT-2026-000102';
    assertInvalid(validatePaymentResponse, withReceipt, `${nonPaidStatus} with non-null receiptNumber`);

    const withPaidAt = readJson('examples/b02/payment-pending-registry.json');
    withPaidAt.status = nonPaidStatus;
    withPaidAt.paidAt = '2026-10-08T11:00:00+01:00';
    assertInvalid(validatePaymentResponse, withPaidAt, `${nonPaidStatus} with non-null paidAt`);
  }

  // Regression: maximum / minimum constraints on apiError.status (400..599)
  const statusAboveMax = readJson('examples/b02/error-503.json');
  statusAboveMax.status = 600;
  assertInvalid(validateApiError, statusAboveMax, 'apiError.status > maximum 599');

  const statusBelowMin = readJson('examples/b02/error-401.json');
  statusBelowMin.status = 399;
  assertInvalid(validateApiError, statusBelowMin, 'apiError.status < minimum 400');

  // Invalid currency & amount
  const badCurrency = readJson('examples/b02/payment-request.json');
  badCurrency.currency = 'EUR';
  assertInvalid(validatePaymentRequest, badCurrency, 'non-MAD currency');

  const zeroAmount = readJson('examples/b02/payment-response.json');
  zeroAmount.amount = 0;
  assertInvalid(validatePaymentResponse, zeroAmount, 'zero payment amount');
});
