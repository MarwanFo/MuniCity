import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const rootDir = path.resolve(__dirname, '..', '..', '..');

test('demo SQL seeds are idempotent (ON CONFLICT DO NOTHING) and aligned with A IDs', () => {
  const taxSeed = fs.readFileSync(path.join(rootDir, 'infra', 'demo', 'seed-taxes.sql'), 'utf8');
  assert.match(taxSeed, /ON CONFLICT .* DO NOTHING/i);
  assert.ok(taxSeed.includes("'cit-42'"));
  assert.ok(taxSeed.includes("'foy-42'"));
  assert.ok(taxSeed.includes("'cit-99'"));

  const paySeed = fs.readFileSync(path.join(rootDir, 'infra', 'demo', 'seed-payments.sql'), 'utf8');
  assert.match(paySeed, /ON CONFLICT .* DO NOTHING/i);
  assert.ok(paySeed.includes("'foy-42'"));
});

test('bootstrap scripts generate random secrets and never hardcode passwords', () => {
  const ps1 = fs.readFileSync(path.join(rootDir, 'infra', 'demo', 'bootstrap-demo.ps1'), 'utf8');
  assert.match(ps1, /RandomNumberGenerator/);
  assert.doesNotMatch(ps1, /demo_db_pass_2026|DemoCitizen!2026/);

  const sh = fs.readFileSync(path.join(rootDir, 'infra', 'demo', 'bootstrap-demo.sh'), 'utf8');
  assert.match(sh, /openssl rand -hex/);
  assert.doesNotMatch(sh, /demo_db_pass_2026|DemoCitizen!2026/);
});
