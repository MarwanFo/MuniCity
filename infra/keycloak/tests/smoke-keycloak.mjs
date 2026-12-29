import fs from 'node:fs';
import path from 'node:path';
import crypto from 'node:crypto';
import assert from 'node:assert/strict';
import { fileURLToPath } from 'node:url';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const envPath = path.resolve(__dirname, '..', '.env.keycloak');

const env = Object.fromEntries(
  fs.readFileSync(envPath, 'utf8')
    .split(/\r?\n/)
    .filter((l) => /^[A-Z0-9_]+=/.test(l))
    .map((l) => {
      const i = l.indexOf('=');
      return [l.slice(0, i), l.slice(i + 1)];
    }),
);

const base = `http://127.0.0.1:${env.KEYCLOAK_PORT || '8180'}/realms/${env.KEYCLOAK_REALM || 'municity'}`;

// 1. OIDC discovery
const discRes = await fetch(`${base}/.well-known/openid-configuration`);
assert.equal(discRes.status, 200);
const disc = await discRes.json();
assert.equal(disc.issuer, base);
console.log('1_OIDC_DISCOVERY_OK:', disc.issuer);

// 2. Authorization Code login page renders MuniCity theme + native Keycloak form (PKCE S256)
const verifier = crypto.randomBytes(32).toString('base64url');
const codeChallenge = crypto.createHash('sha256').update(verifier).digest('base64url');
const authUrl = new URL(disc.authorization_endpoint);
authUrl.searchParams.set('client_id', 'municity-core');
authUrl.searchParams.set('response_type', 'code');
authUrl.searchParams.set('scope', 'openid');
authUrl.searchParams.set('redirect_uri', 'http://127.0.0.1:8081/municity/connexion');
authUrl.searchParams.set('code_challenge', codeChallenge);
authUrl.searchParams.set('code_challenge_method', 'S256');
const loginRes = await fetch(authUrl, { redirect: 'manual' });
assert.equal(loginRes.status, 200, `Expected 200 login page, got ${loginRes.status}`);
const html = await loginRes.text();
assert.match(html, /municity\.css/);
assert.match(html, /MuniCity/);
assert.match(html, /kc-form-login/);
console.log('2_LOGIN_THEME_AND_FORM_OK (PKCE S256 enforced)');

// 3. Reject missing PKCE code_challenge
const noPkceUrl = new URL(authUrl);
noPkceUrl.searchParams.delete('code_challenge');
noPkceUrl.searchParams.delete('code_challenge_method');
const noPkceRes = await fetch(noPkceUrl, { redirect: 'manual' });
assert.ok([302, 400].includes(noPkceRes.status));
assert.match(noPkceRes.headers.get('location') || '', /error=invalid_request/);
console.log('3_MISSING_PKCE_REJECTED:', noPkceRes.status);

// 4. Reject invalid redirect URI
const badAuthUrl = new URL(authUrl);
badAuthUrl.searchParams.set('redirect_uri', 'https://evil.example/cb');
const badAuthRes = await fetch(badAuthUrl, { redirect: 'manual' });
assert.equal(badAuthRes.status, 400);
console.log('4_INVALID_REDIRECT_REJECTED:', badAuthRes.status);

// 5. Reject wrong client_credentials secret
const badTokRes = await fetch(disc.token_endpoint, {
  method: 'POST',
  headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
  body: new URLSearchParams({
    grant_type: 'client_credentials',
    client_id: 'core-service-client',
    client_secret: 'wrong-secret',
  }),
});
assert.equal(badTokRes.status, 401);
console.log('5_WRONG_SECRET_REJECTED:', badTokRes.status);

// 6. Real client_credentials JWT + RS256 JWKS verification
const tokRes = await fetch(disc.token_endpoint, {
  method: 'POST',
  headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
  body: new URLSearchParams({
    grant_type: 'client_credentials',
    client_id: 'core-service-client',
    client_secret: env.CORE_SERVICE_CLIENT_SECRET,
  }),
});
assert.equal(tokRes.status, 200);
const { access_token: jwt, expires_in: expiresIn } = await tokRes.json();
const [hdrB64, payB64, sigB64] = jwt.split('.');
const header = JSON.parse(Buffer.from(hdrB64, 'base64url').toString());
const payload = JSON.parse(Buffer.from(payB64, 'base64url').toString());
assert.equal(header.alg, 'RS256');
assert.ok(Array.isArray(payload.aud) ? payload.aud.includes('municity-api') : payload.aud === 'municity-api');
assert.ok(payload.resource_access?.['municity-api']?.roles?.includes('SERVICE_INTERNE'));
const nowSec = Math.floor(Date.now() / 1000);
assert.ok(payload.exp > nowSec);

const jwks = await (await fetch(disc.jwks_uri)).json();
const jwk = jwks.keys.find((k) => k.kid === header.kid);
assert.ok(jwk);
const pubKey = crypto.createPublicKey({ key: jwk, format: 'jwk' });
assert.equal(crypto.verify('RSA-SHA256', Buffer.from(`${hdrB64}.${payB64}`), pubKey, Buffer.from(sigB64, 'base64url')), true);
console.log(`6_S2S_JWT_RS256_JWKS_OK: exp_in=${expiresIn}s aud=${JSON.stringify(payload.aud)} roles=${JSON.stringify(payload.resource_access['municity-api'].roles)}`);

// 7. Expired / tampered JWT rejected
const expiredPayload = Buffer.from(JSON.stringify({ ...payload, exp: nowSec - 60 })).toString('base64url');
const expiredFakeJwt = `${hdrB64}.${expiredPayload}.${sigB64}`;
const expiredSigOk = crypto.verify('RSA-SHA256', Buffer.from(`${hdrB64}.${expiredPayload}`), pubKey, Buffer.from(sigB64, 'base64url'));
assert.equal(expiredSigOk, false);
const uiExpired = await fetch(disc.userinfo_endpoint, { headers: { Authorization: `Bearer ${expiredFakeJwt}` } });
assert.equal(uiExpired.status, 401);
console.log(`7_EXPIRED_TOKEN_REJECTED: sig_ok=false userinfo_http=${uiExpired.status}`);

// 8. Real Authorization Code login flow for demo citizen (validates A08 groups, citizenId, aud, sub)
const cookies = (loginRes.headers.getSetCookie ? loginRes.headers.getSetCookie() : []).map((c) => c.split(';')[0]);
const actionMatch = html.match(/action="([^"]+)"/);
assert.ok(actionMatch, 'login form action found');
const formAction = actionMatch[1].replace(/&amp;/g, '&');
const postLogin = await fetch(formAction, {
  method: 'POST',
  redirect: 'manual',
  headers: {
    'Content-Type': 'application/x-www-form-urlencoded',
    Cookie: cookies.join('; '),
  },
  body: new URLSearchParams({
    username: env.DEMO_CITIZEN_USERNAME,
    password: env.DEMO_CITIZEN_PASSWORD,
  }),
});
assert.equal(postLogin.status, 302, `Expected 302 redirect with auth code, got ${postLogin.status}`);
const code = new URL(postLogin.headers.get('location')).searchParams.get('code');
assert.ok(code, 'Authorization code returned');

const citizenTokRes = await fetch(disc.token_endpoint, {
  method: 'POST',
  headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
  body: new URLSearchParams({
    grant_type: 'authorization_code',
    client_id: 'municity-core',
    client_secret: env.MUNICITY_OIDC_CLIENT_SECRET,
    redirect_uri: 'http://127.0.0.1:8081/municity/connexion',
    code,
    code_verifier: verifier,
  }),
});
assert.equal(citizenTokRes.status, 200, `Token exchange failed (${citizenTokRes.status}): ${citizenTokRes.status !== 200 ? await citizenTokRes.text() : ''}`);
const citizenTokens = await citizenTokRes.json();
const idClaims = JSON.parse(Buffer.from(citizenTokens.id_token.split('.')[1], 'base64url').toString());
assert.ok(Array.isArray(idClaims.groups) && idClaims.groups.includes('CITOYEN'), 'groups must contain CITOYEN for A08');
assert.equal(idClaims.citizenId, 'cit-42');
assert.ok(idClaims.sub);

const uiRes = await fetch(disc.userinfo_endpoint, {
  headers: { Authorization: `Bearer ${citizenTokens.access_token}` },
});
assert.equal(uiRes.status, 200);
const userinfo = await uiRes.json();
assert.ok(Array.isArray(userinfo.groups) && userinfo.groups.includes('CITOYEN'));
assert.equal(userinfo.sub, idClaims.sub);
assert.equal(userinfo.citizenId, 'cit-42');
console.log(`8_CITIZEN_AUTH_CODE_PKCE_OK: sub=${idClaims.sub} groups=${JSON.stringify(idClaims.groups)} citizenId=${idClaims.citizenId} aud=${JSON.stringify(idClaims.aud)}`);
