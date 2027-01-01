import { randomBytes } from 'node:crypto';
import { chmodSync, chownSync, existsSync, readFileSync, writeFileSync } from 'node:fs';

// Les volumes des bases et celui des secrets suivent le même cycle de vie.
function secret(name) {
  const file = '/private/' + name;
  if (!existsSync(file)) writeFileSync(file, randomBytes(24).toString('hex'), { mode: 0o600 });
  return readFileSync(file, 'utf8');
}
function save(path, content, uid = 1000) {
  writeFileSync(path, content, { mode: 0o600 });
  chownSync(path, uid, uid);
}
function env(service, vars, uid) {
  save('/' + service + '/env', Object.entries(vars).map(([key,value]) =>
    'export ' + key + '=' + value).join('\n') + '\n', uid);
}
for (const db of ['core','notifications','taxes','payments','reports']) {
  const password = '/db-' + db + '/password';
  save(password, secret(db), 1000);
  // Le volume est propre à cette base et à son client, avec des UID distincts.
  chmodSync(password, 0o444);
}
chownSync('/broker-data', 1001, 1001);
chownSync('/kc-data', 1000, 1000);
env('broker', { ARTEMIS_PASSWORD: secret('artemis') }, 1001);
env('report', { REPORT_JMS_PASSWORD: secret('artemis') });
env('notification', { NOTIFICATION_DB_PASSWORD: secret('notifications'), ARTEMIS_PASSWORD: secret('artemis') });
env('grafana', { GF_SECURITY_ADMIN_PASSWORD: secret('grafana') }, 472);
env('core', {
  MUNICITY_DB_PASSWORD: secret('core'),
  MUNICITY_JMS_PASSWORD: secret('artemis'),
  MUNICITY_OIDC_CLIENT_SECRET: secret('portal-local'),
  MUNICITY_CORE_CLIENT_SECRET: secret('core-service-client'),
  MUNICITY_KC_CLIENT_SECRET: secret('municity-admin-client')
});
env('keycloak', { KC_BOOTSTRAP_ADMIN_PASSWORD: secret('admin') });
const realm = JSON.parse(readFileSync('/config/realm.json', 'utf8'));
realm.users = [];
for (const client of realm.clients) {
  if (client.bearerOnly) continue;
  client.secret = secret(client.clientId);
  if (client.serviceAccountsEnabled) {
    const roles = client.clientId === 'municity-admin-client'
      ? { 'realm-management': ['manage-users','view-realm'] }
      : { 'municity-api': ['SERVICE_INTERNE'] };
    realm.users.push({ username: 'service-account-' + client.clientId, enabled: true,
      serviceAccountClientId: client.clientId, clientRoles: roles });
  }
}
// Soteria 3 (Jakarta EE 10) utilise un client confidentiel avec secret côté serveur.
const core = structuredClone(realm.clients.find(c => c.clientId === 'municity-core'));
core.clientId = 'portal-local';
core.name = 'Portail local Jakarta EE 10';
core.secret = secret('portal-local');
core.attributes = {};
realm.clients.push(core);
const portal = 'http://127.0.0.1:8090';
core.redirectUris = [portal + '/municity/connexion'];
core.webOrigins = [portal];
core.attributes['post.logout.redirect.uris'] = portal + '/municity/';
const accounts = [
  ['citoyen','CITOYEN','demo-a18-1','a1800004-0000-4000-8000-000000000001'],
  ['citoyen2','CITOYEN','demo-a18-2','a1800004-0000-4000-8000-000000000002'],
  ['guichet','AGENT_GUICHET'], ['instructeur','INSTRUCTEUR'], ['responsable','RESPONSABLE_SERVICE'],
  ['regisseur','REGISSEUR'], ['voirie','TECHNICIEN_VOIRIE'], ['admin','ADMIN']
];
for (const [name,role,id,citizenId] of accounts) {
  realm.users.push({ id: id ?? name + '-demo', username: name + '.demo', enabled: true,
    firstName: name, lastName: 'Demo', email: name + '@example.test', emailVerified: true,
    realmRoles: [role], attributes: citizenId ? { citizenId: [citizenId] } : {},
    credentials: [{ type: 'password', value: secret('demo'), temporary: false }] });
}
save('/realm/municity-realm.json', JSON.stringify(realm));
