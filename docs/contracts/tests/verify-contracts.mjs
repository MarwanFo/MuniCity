import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const contractsDir = path.resolve(__dirname, '..');

function readJson(relativePath) {
  return JSON.parse(fs.readFileSync(path.join(contractsDir, relativePath), 'utf8'));
}

const eventsSchema = readJson('events-v1.schema.json');
const b02Schema = readJson('b02-contracts.schema.json');

/**
 * Resolves a local JSON Pointer (#/$defs/...) within the root schema document.
 */
function resolveRef(rootSchema, ref) {
  if (!ref.startsWith('#/')) {
    throw new Error(`Unsupported $ref: ${ref}`);
  }
  const parts = ref.slice(2).split('/');
  let current = rootSchema;
  for (const part of parts) {
    current = current?.[part];
  }
  if (!current || typeof current !== 'object') {
    throw new Error(`Unresolvable $ref: ${ref}`);
  }
  return current;
}

function matchesType(value, typeSpec) {
  const types = Array.isArray(typeSpec) ? typeSpec : [typeSpec];
  return types.some((t) => {
    if (t === 'null') return value === null;
    if (t === 'array') return Array.isArray(value);
    if (t === 'object') return value !== null && typeof value === 'object' && !Array.isArray(value);
    if (t === 'integer') return typeof value === 'number' && Number.isInteger(value);
    if (t === 'number') return typeof value === 'number' && Number.isFinite(value);
    if (t === 'boolean') return typeof value === 'boolean';
    if (t === 'string') return typeof value === 'string';
    return false;
  });
}

function checkFormat(value, format) {
  if (typeof value !== 'string') return true;
  if (format === 'uuid') {
    return /^[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}$/.test(value);
  }
  if (format === 'date-time') {
    return /^[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}:[0-9]{2}(\.[0-9]+)?(Z|[+-][0-9]{2}:[0-9]{2})$/.test(value)
      && !Number.isNaN(Date.parse(value));
  }
  if (format === 'email') {
    return /^[^@\s]+@[^@\s]+$/.test(value);
  }
  return true;
}

/**
 * Evaluates a value against a JSON Schema Draft 2020-12 node, returning
 * { valid: boolean, errors: string[], evaluatedProps: Set<string> }.
 * Tracks evaluated properties across $ref, properties, oneOf, allOf, and if/then/else
 * so `unevaluatedProperties: false` is enforced accurately.
 */
function evaluateSchema(rootSchema, schemaNode, value, pointer = '$') {
  const errors = [];
  const evaluatedProps = new Set();

  if (schemaNode.$ref) {
    const target = resolveRef(rootSchema, schemaNode.$ref);
    const res = evaluateSchema(rootSchema, target, value, pointer);
    errors.push(...res.errors);
    for (const p of res.evaluatedProps) evaluatedProps.add(p);
  }

  if (schemaNode.type !== undefined && !matchesType(value, schemaNode.type)) {
    errors.push(`${pointer}: expected type ${JSON.stringify(schemaNode.type)}`);
  }

  if ('const' in schemaNode && value !== schemaNode.const) {
    errors.push(`${pointer}: expected const ${JSON.stringify(schemaNode.const)}, got ${JSON.stringify(value)}`);
  }

  if (schemaNode.enum && !schemaNode.enum.includes(value)) {
    errors.push(`${pointer}: expected one of ${JSON.stringify(schemaNode.enum)}, got ${JSON.stringify(value)}`);
  }

  if (typeof value === 'string') {
    if (schemaNode.pattern && !new RegExp(schemaNode.pattern).test(value)) {
      errors.push(`${pointer}: string ${JSON.stringify(value)} does not match ${schemaNode.pattern}`);
    }
    if (schemaNode.format && !checkFormat(value, schemaNode.format)) {
      errors.push(`${pointer}: string ${JSON.stringify(value)} fails format ${schemaNode.format}`);
    }
  }

  if (typeof value === 'number') {
    if (schemaNode.minimum !== undefined && value < schemaNode.minimum) {
      errors.push(`${pointer}: ${value} < minimum ${schemaNode.minimum}`);
    }
    if (schemaNode.exclusiveMinimum !== undefined && value <= schemaNode.exclusiveMinimum) {
      errors.push(`${pointer}: ${value} <= exclusiveMinimum ${schemaNode.exclusiveMinimum}`);
    }
  }

  if (Array.isArray(value)) {
    if (schemaNode.minItems !== undefined && value.length < schemaNode.minItems) {
      errors.push(`${pointer}: array length ${value.length} < minItems ${schemaNode.minItems}`);
    }
    if (schemaNode.items) {
      value.forEach((item, idx) => {
        const res = evaluateSchema(rootSchema, schemaNode.items, item, `${pointer}[${idx}]`);
        errors.push(...res.errors);
      });
    }
  }

  if (value !== null && typeof value === 'object' && !Array.isArray(value)) {
    if (schemaNode.required) {
      for (const reqKey of schemaNode.required) {
        if (!Object.prototype.hasOwnProperty.call(value, reqKey)) {
          errors.push(`${pointer}: missing required property "${reqKey}"`);
        }
      }
    }

    if (schemaNode.properties) {
      for (const [propName, propSchema] of Object.entries(schemaNode.properties)) {
        if (Object.prototype.hasOwnProperty.call(value, propName)) {
          evaluatedProps.add(propName);
          const res = evaluateSchema(rootSchema, propSchema, value[propName], `${pointer}.${propName}`);
          errors.push(...res.errors);
        }
      }
    }

    if (schemaNode.additionalProperties === false) {
      const allowed = new Set(Object.keys(schemaNode.properties || {}));
      for (const key of Object.keys(value)) {
        if (!allowed.has(key)) {
          errors.push(`${pointer}: additional property "${key}" is not allowed`);
        }
      }
    }
  }

  if (schemaNode.allOf) {
    for (const sub of schemaNode.allOf) {
      const res = evaluateSchema(rootSchema, sub, value, pointer);
      errors.push(...res.errors);
      for (const p of res.evaluatedProps) evaluatedProps.add(p);
    }
  }

  if (schemaNode.oneOf) {
    const subResults = schemaNode.oneOf.map((sub) => evaluateSchema(rootSchema, sub, value, pointer));
    const passing = subResults.filter((r) => r.valid);
    if (passing.length !== 1) {
      errors.push(`${pointer}: expected exactly 1 oneOf branch to match, matched ${passing.length}`);
    } else {
      for (const p of passing[0].evaluatedProps) evaluatedProps.add(p);
    }
  }

  if (schemaNode.if) {
    const cond = evaluateSchema(rootSchema, schemaNode.if, value, pointer);
    for (const p of cond.evaluatedProps) evaluatedProps.add(p);
    if (cond.valid && schemaNode.then) {
      const thenRes = evaluateSchema(rootSchema, schemaNode.then, value, pointer);
      errors.push(...thenRes.errors);
      for (const p of thenRes.evaluatedProps) evaluatedProps.add(p);
    } else if (!cond.valid && schemaNode.else) {
      const elseRes = evaluateSchema(rootSchema, schemaNode.else, value, pointer);
      errors.push(...elseRes.errors);
      for (const p of elseRes.evaluatedProps) evaluatedProps.add(p);
    }
  }

  if (schemaNode.unevaluatedProperties === false && value !== null && typeof value === 'object' && !Array.isArray(value)) {
    for (const key of Object.keys(value)) {
      if (!evaluatedProps.has(key)) {
        errors.push(`${pointer}: unevaluated property "${key}" is not allowed`);
      }
    }
  }

  return { valid: errors.length === 0, errors, evaluatedProps };
}

function assertValid(rootSchema, schemaNode, value, label) {
  const res = evaluateSchema(rootSchema, schemaNode, value);
  assert.equal(res.valid, true, `${label} failed schema validation:\n${res.errors.join('\n')}`);
}

function assertInvalid(rootSchema, schemaNode, value, label) {
  const res = evaluateSchema(rootSchema, schemaNode, value);
  assert.equal(res.valid, false, `${label} was expected to fail schema validation, but passed`);
}

test('A02 valid event examples validate against events-v1.schema.json', () => {
  const booked = readJson('examples/appointment-booked.json');
  assertValid(eventsSchema, eventsSchema, booked, 'appointment-booked.json');
  assert.equal(booked.appointmentId, 'rdv-17');

  const cancelled = readJson('examples/appointment-cancelled.json');
  assertValid(eventsSchema, eventsSchema, cancelled, 'appointment-cancelled.json');
  assert.equal(cancelled.reasonCode, 'UNCONFIRMED');

  const decision = readJson('examples/decision-issued.json');
  assertValid(eventsSchema, eventsSchema, decision, 'decision-issued.json');
  assert.equal(decision.applicationId, 'dem-54');
  assert.equal(decision.outcome, 'APPROVED');
});

test('A02 invalid event payloads are rejected by events-v1.schema.json', () => {
  const cancelledMissingReason = readJson('examples/appointment-cancelled.json');
  delete cancelledMissingReason.reasonCode;
  assertInvalid(eventsSchema, eventsSchema, cancelledMissingReason, 'cancelled without reasonCode');

  const decisionInvalidOutcome = readJson('examples/decision-issued.json');
  decisionInvalidOutcome.outcome = 'PENDING';
  assertInvalid(eventsSchema, eventsSchema, decisionInvalidOutcome, 'decision with PENDING outcome');

  const decisionExtraField = readJson('examples/decision-issued.json');
  decisionExtraField.cin = 'AB123456';
  assertInvalid(eventsSchema, eventsSchema, decisionExtraField, 'decision with extra cin field');
});

test('B02 valid contract examples validate against b02-contracts.schema.json', () => {
  assertValid(b02Schema, b02Schema.$defs.identityClaims, readJson('examples/b02/identity-claims.json'), 'identity-claims.json');
  assertValid(b02Schema, b02Schema.$defs.eligibilityResponse, readJson('examples/b02/eligibility-eligible.json'), 'eligibility-eligible.json');
  assertValid(b02Schema, b02Schema.$defs.eligibilityResponse, readJson('examples/b02/eligibility-ineligible.json'), 'eligibility-ineligible.json');
  assertValid(b02Schema, b02Schema.$defs.paymentRequest, readJson('examples/b02/payment-request.json'), 'payment-request.json');
  assertValid(b02Schema, b02Schema.$defs.paymentResponse, readJson('examples/b02/payment-response.json'), 'payment-response.json');
  assertValid(b02Schema, b02Schema.$defs.paymentResponse, readJson('examples/b02/payment-pending-registry.json'), 'payment-pending-registry.json');

  for (const errFile of ['error-401.json', 'error-403.json', 'error-409.json', 'error-503.json']) {
    assertValid(b02Schema, b02Schema.$defs.apiError, readJson(`examples/b02/${errFile}`), errFile);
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
    assertValid(b02Schema, b02Schema.$defs.identityClaims, claims, `role ${role}`);
  }
});

test('B02 negative tests: invalid roles, inconsistent eligibility, and invalid PAID payments are rejected', () => {
  // Invalid / legacy roles
  for (const badRole of ['ADMIN_FISCAL', 'ADMIN_TECHNIQUE', 'SUPERUSER']) {
    const badClaims = readJson('examples/b02/identity-claims.json');
    badClaims.realm_access.roles = [badRole];
    assertInvalid(b02Schema, b02Schema.$defs.identityClaims, badClaims, `invalid role ${badRole}`);
  }

  // Inconsistent eligibility responses
  const eligibleWithUnpaid = {
    citizenId: 'cit-42',
    eligible: true,
    reason: 'UNPAID_TAX_NOTICE',
    checkedAt: '2026-10-08T10:15:00+01:00',
  };
  assertInvalid(b02Schema, b02Schema.$defs.eligibilityResponse, eligibleWithUnpaid, 'eligible=true with UNPAID_TAX_NOTICE');

  const ineligibleWithClear = {
    citizenId: 'cit-42',
    eligible: false,
    reason: 'CLEAR',
    checkedAt: '2026-10-08T10:15:00+01:00',
  };
  assertInvalid(b02Schema, b02Schema.$defs.eligibilityResponse, ineligibleWithClear, 'eligible=false with CLEAR');

  // PAID payment without receiptNumber
  const paidWithoutReceipt = readJson('examples/b02/payment-response.json');
  paidWithoutReceipt.receiptNumber = null;
  assertInvalid(b02Schema, b02Schema.$defs.paymentResponse, paidWithoutReceipt, 'PAID without receiptNumber');

  // PAID payment with blank receiptNumber
  const paidBlankReceipt = readJson('examples/b02/payment-response.json');
  paidBlankReceipt.receiptNumber = '   ';
  assertInvalid(b02Schema, b02Schema.$defs.paymentResponse, paidBlankReceipt, 'PAID with blank receiptNumber');

  // PAID payment without paidAt
  const paidWithoutDate = readJson('examples/b02/payment-response.json');
  paidWithoutDate.paidAt = null;
  assertInvalid(b02Schema, b02Schema.$defs.paymentResponse, paidWithoutDate, 'PAID without paidAt');

  // Invalid currency & amount
  const badCurrency = readJson('examples/b02/payment-request.json');
  badCurrency.currency = 'EUR';
  assertInvalid(b02Schema, b02Schema.$defs.paymentRequest, badCurrency, 'non-MAD currency');

  const zeroAmount = readJson('examples/b02/payment-response.json');
  zeroAmount.amount = 0;
  assertInvalid(b02Schema, b02Schema.$defs.paymentResponse, zeroAmount, 'zero payment amount');
});
