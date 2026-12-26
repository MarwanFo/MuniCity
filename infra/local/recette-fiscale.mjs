// Recette sur les données isolées de municity-recette, depuis la racine du dépôt.
import assert from 'node:assert/strict';
import { execFileSync } from 'node:child_process';
import { createHash, randomBytes, randomUUID } from 'node:crypto';
import { setTimeout as delay } from 'node:timers/promises';

const project = 'municity-recette';
assert.equal(process.env.COMPOSE_PROJECT_NAME, project, 'Utiliser uniquement la base de recette');
const [password, secret] = execFileSync('docker', [
  'compose', '-p', project, 'run', '--rm', '--no-deps', '-T', 'init',
  'sh', '-c', 'cat /private/demo; echo; cat /private/municity-core'
], { encoding: 'utf8' }).trim().split(/\s+/);

async function login(username) {
  const base = 'http://127.0.0.1:8180/realms/municity/protocol/openid-connect/';
  const verifier = randomBytes(32).toString('base64url');
  const params = { client_id: 'municity-core', redirect_uri: 'http://127.0.0.1:8081/municity/connexion' };
  const page = await fetch(base + 'auth?' + new URLSearchParams({
    ...params, scope: 'openid', response_type: 'code', code_challenge_method: 'S256',
    code_challenge: createHash('sha256').update(verifier).digest('base64url')
  }), { redirect: 'error' });
  const action = (await page.text()).match(/<form[^>]*action="([^"]+)"/)?.[1].replaceAll('&amp;', '&');
  assert.ok(action?.startsWith('http://127.0.0.1:8180/realms/municity/'));
  const response = await fetch(action, {
    method: 'POST', redirect: 'manual', body: new URLSearchParams({ username, password }),
    headers: { cookie: page.headers.getSetCookie().map(c => c.split(';')[0]).join('; ') }
  });
  assert.equal(response.status, 302);
  const code = new URL(response.headers.get('location')).searchParams.get('code');
  const token = await fetch(base + 'token', {
    method: 'POST', redirect: 'error', body: new URLSearchParams({
      ...params, grant_type: 'authorization_code', code, code_verifier: verifier, client_secret: secret
    })
  });
  assert.equal(token.status, 200);
  const { access_token } = await token.json();
  assert.ok(access_token);
  return access_token;
}

async function api(token, path, expected, data, key) {
  const headers = { Authorization: 'Bearer ' + token, 'Content-Type': 'application/json' };
  if (key) headers['Idempotency-Key'] = key;
  const result = await fetch('http://127.0.0.1:8090/api/v1/' + path, {
    method: data ? 'POST' : 'GET', headers, body: JSON.stringify(data),
    redirect: 'error', signal: AbortSignal.timeout(12000)
  });
  console.log(path, result.status);
  assert.equal(result.status, expected);
  return result.json();
}

const other = await login('citoyen.demo');
const owner = await login('citoyen2.demo');
const citizenId = 'a1800004-0000-4000-8000-000000000002';
const eligibility = 'taxpayers/' + citizenId + '/eligibility';
const referenceId = 'AVIS-2025-0099';
const notice = async () => (await api(owner, 'taxes/notices', 200)).find(n => n.reference === referenceId);
const bill = await notice();
assert.equal(bill?.status, 'OVERDUE', 'Ce test nécessite un avis de recette encore impayé');
assert.equal((await api(owner, eligibility, 200)).eligible, false);
const payment = { referenceId, citizenId, method: 'CARD_SIMULATED', currency: 'MAD' };
const key = randomUUID();
await api(other, 'payments', 403, payment, key);
const paid = await api(owner, 'payments', 201, payment, key);
assert.equal(paid.amount, bill.totalAmountMad);
assert.match(paid.receiptNumber, /^QUIT-\d{4}-\d+$/);
await api(owner, 'payments', 409, { ...payment, referenceId: bill.id }, randomUUID());
for (let i = 0; i < 15 && (await notice()).status !== 'PAID'; i++) await delay(3000);
assert.equal((await notice()).status, 'PAID');
assert.equal((await api(owner, eligibility, 200)).eligible, true);
assert.equal((await api(owner, 'payments', 200, payment, key)).paymentId, paid.paymentId);
await api(owner, 'payments', 409, payment, randomUUID());
console.log('OK : avis soldé, éligibilité rétablie, encaissement unique de', paid.amount, 'MAD');
