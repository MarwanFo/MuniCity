import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';

const root = process.cwd();
const docPath = path.join(root, 'docs', 'services', 'validation-finale-b20.md');

test('validation-finale-b20.md covers B01-B20 inventory and A20 alignment', () => {
  const content = fs.readFileSync(docPath, 'utf8');
  for (let i = 1; i <= 20; i += 1) {
    const code = `B${String(i).padStart(2, '0')}`;
    assert.ok(content.includes(code), `Missing ${code} in inventory`);
  }
  assert.ok(content.includes('docs/recette/recette-commune.md'), 'Missing A20 cross-reference');
  assert.ok(content.includes('RM-03') && content.includes('RM-04'), 'Missing RM-03/RM-04 coverage');
});

test('validation-finale-b20.md documents v1.0.0 no-build prod compose and Gateway checks', () => {
  const content = fs.readFileSync(docPath, 'utf8');
  assert.ok(content.includes('docker-compose.prod.yml'), 'Missing docker-compose.prod.yml');
  assert.ok(content.includes('v1.0.0'), 'Missing v1.0.0 tag instructions');
  assert.ok(content.includes('pull') && content.includes('up -d --wait'), 'Missing pull/up without local build');
  assert.ok(content.includes('http://localhost:8090'), 'Missing Gateway :8090 URL');
  assert.ok(content.includes('/ws/notifications'), 'Missing WebSocket check');
  assert.ok(content.includes('X-Correlation-Id'), 'Missing correlation ID check');
});
