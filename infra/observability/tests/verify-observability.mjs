import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const rootDir = path.resolve(__dirname, '..', '..', '..');

test('prometheus.yml scrapes core, gateway, tax, payment, notification and artemis', () => {
  const promPath = path.join(rootDir, 'infra', 'prometheus', 'prometheus.yml');
  const content = fs.readFileSync(promPath, 'utf8');
  for (const job of [
    'municity-gateway',
    'municity-tax-service',
    'municity-payment-service',
    'municity-core',
    'municity-notification-service',
    'municity-artemis',
  ]) {
    assert.ok(content.includes(job), `Missing scrape job ${job}`);
  }
});

test('Grafana dashboard provisions throughput, p95 latency, 5xx errors and JMS queue depth', () => {
  const dashPath = path.join(rootDir, 'infra', 'grafana', 'provisioning', 'dashboards', 'municity-overview.json');
  const dash = JSON.parse(fs.readFileSync(dashPath, 'utf8'));
  assert.equal(dash.uid, 'municity-overview');
  assert.equal(dash.timezone, 'Africa/Casablanca');
  assert.equal(dash.panels.length, 4);

  const allExpr = dash.panels.flatMap((p) => p.targets.map((t) => t.expr)).join('\n');
  assert.match(allExpr, /http_server_requests_seconds_count/);
  assert.match(allExpr, /histogram_quantile\(0\.95/);
  assert.match(allExpr, /status=~"5\.\."/);
  assert.match(allExpr, /artemis_message_count/);
  assert.match(allExpr, /\bup\b/);
});
