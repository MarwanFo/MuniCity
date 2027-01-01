import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const servicesDocsDir = path.resolve(__dirname, '..');

test('Postman collection parses cleanly and covers all B services + WSDL', () => {
  const colPath = path.join(servicesDocsDir, 'postman', 'municity-b.postman_collection.json');
  const col = JSON.parse(fs.readFileSync(colPath, 'utf8'));
  assert.ok(Array.isArray(col.item) && col.item.length >= 8);
  const urls = col.item.map((i) => i.request.url);
  assert.ok(urls.some((u) => u.includes('/api/v1/taxpayers/cit-42/eligibility')));
  assert.ok(urls.some((u) => u.includes('/api/v1/taxes/openapi')));
  assert.ok(urls.some((u) => u.includes('/api/v1/payments/exemptions/calculate')));
  assert.ok(urls.some((u) => u.includes('/receipt.pdf')));
  assert.ok(urls.some((u) => u.includes('/api/v1/notifications')));
  assert.ok(urls.some((u) => u.includes('/ws/registry?wsdl')));
});

test('rapport-b19.md includes RM-03 sequence diagram, deployment diagram and balance', () => {
  const rapport = fs.readFileSync(path.join(servicesDocsDir, 'rapport-b19.md'), 'utf8');
  assert.match(rapport, /sequenceDiagram/);
  assert.match(rapport, /EN_ATTENTE_REGISTRE_NATIONAL/);
  assert.match(rapport, /flowchart TB/);
  assert.match(rapport, /Bilan individuel/);
});
