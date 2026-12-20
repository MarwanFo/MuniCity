import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const contractsDir = path.resolve(__dirname, '..');

const UUID_RE = /^[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}$/;
const INSTANT_RE = /^[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}:[0-9]{2}(\.[0-9]+)?(Z|[+-][0-9]{2}:[0-9]{2})$/;
const EMAIL_RE = /^[^@\s]+@[^@\s]+$/;
const NON_BLANK_RE = /\S/;

const ROLES = new Set([
  'CITOYEN',
  'AGENT_GUICHET',
  'INSTRUCTEUR',
  'RESPONSABLE_SERVICE',
  'REGISSEUR',
  'ADMIN_FISCAL',
  'ADMIN_TECHNIQUE',
]);

function readJson(relativePath) {
  const fullPath = path.join(contractsDir, relativePath);
  return JSON.parse(fs.readFileSync(fullPath, 'utf8'));
}

function hasExactKeys(obj, expectedKeys) {
  const actual = Object.keys(obj).sort();
  const expected = [...expectedKeys].sort();
  return actual.length === expected.length && actual.every((k, i) => k === expected[i]);
}

function validateEventV1(evt) {
  assert.equal(evt.version, 1);
  assert.match(evt.eventId, UUID_RE);
  assert.match(evt.occurredAt, INSTANT_RE);
  assert.match(evt.correlationId, NON_BLANK_RE);
  assert.match(evt.citizenId, NON_BLANK_RE);
  assert.match(evt.recipientEmail, EMAIL_RE);

  if (evt.type === 'AppointmentBooked') {
    assert.ok(hasExactKeys(evt, [
      'version', 'type', 'eventId', 'occurredAt', 'correlationId',
      'citizenId', 'recipientEmail', 'appointmentId', 'annexId', 'startsAt',
    ]));
    assert.match(evt.appointmentId, NON_BLANK_RE);
    assert.match(evt.annexId, NON_BLANK_RE);
    assert.match(evt.startsAt, INSTANT_RE);
  } else if (evt.type === 'AppointmentCancelled') {
    assert.ok(hasExactKeys(evt, [
      'version', 'type', 'eventId', 'occurredAt', 'correlationId',
      'citizenId', 'recipientEmail', 'appointmentId', 'annexId', 'startsAt', 'reasonCode',
    ]));
    assert.match(evt.appointmentId, NON_BLANK_RE);
    assert.match(evt.annexId, NON_BLANK_RE);
    assert.match(evt.startsAt, INSTANT_RE);
    assert.ok(['UNCONFIRMED', 'CITIZEN_REQUEST', 'ANNEX_CLOSURE'].includes(evt.reasonCode));
  } else if (evt.type === 'DecisionIssued') {
    assert.ok(hasExactKeys(evt, [
      'version', 'type', 'eventId', 'occurredAt', 'correlationId',
      'citizenId', 'recipientEmail', 'applicationId', 'decisionId', 'outcome',
    ]));
    assert.match(evt.applicationId, NON_BLANK_RE);
    assert.match(evt.decisionId, NON_BLANK_RE);
    assert.ok(['APPROVED', 'REJECTED', 'MORE_INFORMATION_REQUIRED'].includes(evt.outcome));
  } else {
    assert.fail(`Unsupported event type: ${evt.type}`);
  }
}

function validateIdentityClaims(claims) {
  assert.ok(hasExactKeys(claims, [
    'sub', 'aud', 'citizenId', 'email', 'email_verified', 'realm_access', 'exp',
  ]));
  assert.match(claims.sub, UUID_RE);
  assert.ok(Array.isArray(claims.aud) && claims.aud.length >= 1);
  assert.ok(claims.aud.every((a) => a === 'municity-core' || a === 'municity-api'));
  assert.match(claims.citizenId, NON_BLANK_RE);
  assert.match(claims.email, EMAIL_RE);
  assert.equal(typeof claims.email_verified, 'boolean');
  assert.ok(hasExactKeys(claims.realm_access, ['roles']));
  assert.ok(Array.isArray(claims.realm_access.roles) && claims.realm_access.roles.length >= 1);
  assert.ok(claims.realm_access.roles.every((r) => ROLES.has(r)));
  assert.ok(Number.isInteger(claims.exp) && claims.exp > 0);
}

function validateEligibility(dto) {
  assert.ok(hasExactKeys(dto, ['citizenId', 'eligible', 'reason', 'checkedAt']));
  assert.match(dto.citizenId, NON_BLANK_RE);
  assert.equal(typeof dto.eligible, 'boolean');
  assert.ok(['CLEAR', 'UNPAID_TAX_NOTICE', 'UNKNOWN_TAXPAYER'].includes(dto.reason));
  assert.match(dto.checkedAt, INSTANT_RE);
}

function validatePaymentRequest(req) {
  assert.ok(hasExactKeys(req, ['referenceId', 'citizenId', 'method', 'currency']));
  assert.match(req.referenceId, NON_BLANK_RE);
  assert.match(req.citizenId, NON_BLANK_RE);
  assert.ok(['CASH', 'CARD_SIMULATED', 'MOBILE_SIMULATED'].includes(req.method));
  assert.equal(req.currency, 'MAD');
}

function validatePaymentResponse(res) {
  assert.ok(hasExactKeys(res, [
    'paymentId', 'referenceId', 'citizenId', 'amount', 'currency',
    'method', 'status', 'receiptNumber', 'paidAt',
  ]));
  assert.match(res.paymentId, NON_BLANK_RE);
  assert.match(res.referenceId, NON_BLANK_RE);
  assert.match(res.citizenId, NON_BLANK_RE);
  assert.ok(typeof res.amount === 'number' && res.amount > 0);
  assert.equal(res.currency, 'MAD');
  assert.ok(['CASH', 'CARD_SIMULATED', 'MOBILE_SIMULATED'].includes(res.method));
  assert.ok(['PENDING', 'PAID', 'FAILED', 'REFUNDED'].includes(res.status));
  if (res.status === 'PAID') {
    assert.match(res.receiptNumber, NON_BLANK_RE);
    assert.match(res.paidAt, INSTANT_RE);
  }
}

function validateApiError(err) {
  assert.ok(hasExactKeys(err, ['timestamp', 'status', 'error', 'message', 'correlationId', 'path']));
  assert.match(err.timestamp, INSTANT_RE);
  assert.ok(Number.isInteger(err.status) && err.status >= 400 && err.status <= 599);
  assert.match(err.error, NON_BLANK_RE);
  assert.match(err.message, NON_BLANK_RE);
  assert.match(err.correlationId, NON_BLANK_RE);
  assert.match(err.path, NON_BLANK_RE);
}

test('A02 valid event examples deserialize and satisfy schema v1', () => {
  const booked = readJson('examples/appointment-booked.json');
  validateEventV1(booked);
  assert.equal(booked.appointmentId, 'rdv-17');

  const cancelled = readJson('examples/appointment-cancelled.json');
  validateEventV1(cancelled);
  assert.equal(cancelled.reasonCode, 'UNCONFIRMED');

  const decision = readJson('examples/decision-issued.json');
  validateEventV1(decision);
  assert.equal(decision.applicationId, 'dem-54');
  assert.equal(decision.outcome, 'APPROVED');
});

test('A02 invalid event payloads are rejected (DLQ cases)', () => {
  const cancelledMissingReason = readJson('examples/appointment-cancelled.json');
  delete cancelledMissingReason.reasonCode;
  assert.throws(() => validateEventV1(cancelledMissingReason));

  const decisionInvalidOutcome = readJson('examples/decision-issued.json');
  decisionInvalidOutcome.outcome = 'PENDING';
  assert.throws(() => validateEventV1(decisionInvalidOutcome));

  const decisionExtraField = readJson('examples/decision-issued.json');
  decisionExtraField.cin = 'AB123456';
  assert.throws(() => validateEventV1(decisionExtraField));
});

test('B02 valid contract examples deserialize and satisfy schema rules', () => {
  validateIdentityClaims(readJson('examples/b02/identity-claims.json'));

  const eligible = readJson('examples/b02/eligibility-eligible.json');
  validateEligibility(eligible);
  assert.equal(eligible.eligible, true);

  const ineligible = readJson('examples/b02/eligibility-ineligible.json');
  validateEligibility(ineligible);
  assert.equal(ineligible.eligible, false);

  validatePaymentRequest(readJson('examples/b02/payment-request.json'));

  const paymentRes = readJson('examples/b02/payment-response.json');
  validatePaymentResponse(paymentRes);
  assert.equal(paymentRes.amount, 250);

  for (const errFile of ['error-401.json', 'error-403.json', 'error-409.json', 'error-503.json']) {
    validateApiError(readJson(`examples/b02/${errFile}`));
  }
});

test('B02 invalid payloads are rejected', () => {
  const badClaims = readJson('examples/b02/identity-claims.json');
  badClaims.realm_access.roles = ['SUPERUSER'];
  assert.throws(() => validateIdentityClaims(badClaims));

  const badPayment = readJson('examples/b02/payment-response.json');
  badPayment.amount = 0;
  assert.throws(() => validatePaymentResponse(badPayment));

  const badCurrency = readJson('examples/b02/payment-request.json');
  badCurrency.currency = 'EUR';
  assert.throws(() => validatePaymentRequest(badCurrency));
});

