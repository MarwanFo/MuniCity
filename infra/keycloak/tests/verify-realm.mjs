import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const keycloakDir = path.resolve(__dirname, '..');
const realmPath = path.join(keycloakDir, 'realm-municity.json');
const realm = JSON.parse(fs.readFileSync(realmPath, 'utf8'));

const EXPECTED_REALM_ROLES = [
  'ADMIN',
  'AGENT_GUICHET',
  'INSTRUCTEUR',
  'TECHNICIEN_VOIRIE',
  'REGISSEUR',
  'RESPONSABLE_SERVICE',
  'CITOYEN',
];

function walkFiles(dir) {
  const results = [];
  for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
    if (entry.name.startsWith('.env') && !entry.name.endsWith('.example')) continue;
    const full = path.join(dir, entry.name);
    if (entry.isDirectory()) {
      results.push(...walkFiles(full));
    } else {
      results.push(full);
    }
  }
  return results;
}

test('realm municity declares exact 7 business roles and SERVICE_INTERNE client role', () => {
  assert.equal(realm.realm, 'municity');
  assert.equal(realm.enabled, true);

  const roleNames = realm.roles.realm.map((r) => r.name).sort();
  assert.deepEqual(roleNames, [...EXPECTED_REALM_ROLES].sort());

  const apiClientRoles = realm.roles.client?.['municity-api']?.map((r) => r.name) || [];
  assert.deepEqual(apiClientRoles, ['SERVICE_INTERNE']);
});

test('S-05 password policy (12 chars min) and brute force lockout (5 failures) are configured', () => {
  assert.equal(realm.passwordPolicy, 'length(12)');
  assert.equal(realm.bruteForceProtected, true);
  assert.equal(realm.failureFactor, 5);
  assert.equal(realm.accessTokenLifespan, 300);
  assert.equal(realm.loginTheme, 'municity');
  assert.deepEqual(realm.supportedLocales, ['fr', 'en']);
  assert.equal(realm.defaultLocale, 'fr');
});

test('A08 core client, gateway client, audience and S2S clients match contract', () => {
  const byId = new Map(realm.clients.map((c) => [c.clientId, c]));

  for (const id of [
    'municity-core',
    'municity-gateway',
    'municity-api',
    'core-service-client',
    'payment-service-client',
    'municity-admin-client',
  ]) {
    assert.ok(byId.has(id), `Missing client ${id}`);
  }

  const core = byId.get('municity-core');
  assert.equal(core.publicClient, false);
  assert.equal(core.standardFlowEnabled, true);
  assert.equal(core.directAccessGrantsEnabled, false);
  assert.equal(core.attributes['pkce.code.challenge.method'], 'S256');
  assert.ok(core.redirectUris.some((u) => u.endsWith('/municity/connexion')));
  assert.ok(core.attributes['post.logout.redirect.uris'].includes('/municity/'));

  const mappers = new Map(core.protocolMappers.map((m) => [m.name, m]));
  const groupsMapper = mappers.get('realm-roles-to-groups');
  assert.ok(groupsMapper, 'Missing groups protocol mapper for A08');
  assert.equal(groupsMapper.config['claim.name'], 'groups');
  assert.equal(groupsMapper.config['id.token.claim'], 'true');
  assert.equal(groupsMapper.config['userinfo.token.claim'], 'true');
  assert.equal(groupsMapper.config['access.token.claim'], 'true');

  assert.ok(mappers.has('audience-municity-core'));
  assert.ok(mappers.has('audience-municity-api'));
  assert.ok(mappers.has('citizen-id-claim'));

  // Keycloak 24 Declarative User Profile must declare citizenId with admin-only edit
  const upProviders = realm.components?.['org.keycloak.userprofile.UserProfileProvider'] || [];
  assert.ok(upProviders.length === 1, 'Missing declarative-user-profile component');
  const upConfig = JSON.parse(upProviders[0].config['kc.user.profile.config'][0]);
  const citizenAttr = upConfig.attributes.find((a) => a.name === 'citizenId');
  assert.ok(citizenAttr, 'Missing citizenId attribute in Keycloak User Profile');
  assert.deepEqual(citizenAttr.permissions.edit, ['admin']);

  // Separate admin client and S2S clients
  for (const s2s of ['core-service-client', 'payment-service-client', 'municity-admin-client']) {
    const c = byId.get(s2s);
    assert.equal(c.serviceAccountsEnabled, true);
    assert.equal(c.standardFlowEnabled, false);
    assert.equal(c.directAccessGrantsEnabled, false);
  }
});

test('S-16 zero hardcoded secrets or passwords in realm JSON and tracked Keycloak files', () => {
  // No secret field on any client, no users array with credentials
  assert.equal(realm.users, undefined, 'realm JSON must not embed static users/passwords');
  for (const client of realm.clients) {
    assert.equal(client.secret, undefined, `Client ${client.clientId} must not hardcode a secret`);
  }

  for (const file of walkFiles(keycloakDir)) {
    const content = fs.readFileSync(file, 'utf8');
    assert.doesNotMatch(
      content,
      /BEGIN (RSA |EC )?PRIVATE KEY/i,
      `Private key detected in ${file}`,
    );
    if (file.endsWith('.json')) {
      assert.doesNotMatch(content, /"secret"\s*:/i, `Hardcoded secret field in ${file}`);
      assert.doesNotMatch(content, /"credentials"\s*:/i, `Hardcoded credentials in ${file}`);
    }
  }
});

test('MuniCity Keycloak login theme uses DESIGN_SYSTEM.md palette and keeps native forms', () => {
  const cssPath = path.join(keycloakDir, 'themes', 'municity', 'login', 'resources', 'css', 'municity.css');
  const css = fs.readFileSync(cssPath, 'utf8');
  for (const token of ['#f6f8f5', '#ffffff', '#183d37', '#086254', '#034b40', '#dbe5df', '#b9501b']) {
    assert.ok(css.includes(token), `Missing A05 color ${token} in municity.css`);
  }
  const propsPath = path.join(keycloakDir, 'themes', 'municity', 'login', 'theme.properties');
  const props = fs.readFileSync(propsPath, 'utf8');
  assert.match(props, /parent=keycloak/);
  assert.match(props, /locales=fr,en/);
});

