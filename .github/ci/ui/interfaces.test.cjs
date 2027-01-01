const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { setImmediate: settle } = require('node:timers/promises');
const { JSDOM } = require('jsdom');

function page(t, script, html, handler) {
  const dom = new JSDOM(html, { url: 'https://portal.example.test/' });
  t.mock.method(global, 'fetch', handler);
  for (const key of ['window', 'document']) {
    global[key] = key === 'window' ? dom.window : dom.window.document;
    t.after(() => delete global[key]);
  }
  t.after(() => dom.window.close());
  const file = require.resolve(path.resolve(script));
  delete require.cache[file];
  require(file);
  return {
    el: id => dom.window.document.getElementById(id),
    click: async selector => {
      dom.window.document.querySelector(selector).click();
      await settle();
    },
    submit: async id => {
      dom.window.document.getElementById(id).dispatchEvent(new dom.window.Event('submit', {cancelable: true}));
      await settle();
    },
  };
}

function service(t, module, route, handler) {
  const dir = 'services/' + module + '-service/src/main/resources/static/' + route + '/';
  return page(t, dir + route + '.js', fs.readFileSync(dir + 'index.html', 'utf8'), handler);
}

test('signalements submits a positioned report and shows its status', async t => {
  const originalFormData = global.FormData;
  global.FormData = class {
    constructor(form) {
      this.values = new Map(Array.from(form.elements).filter(el => el.name).map(el => [el.name, el.value]));
    }
    get(name) { return this.values.get(name); }
    has(name) { return this.values.has(name); }
  };
  t.after(() => { global.FormData = originalFormData; });
  const dir = 'services/report-service/src/main/resources/static/api/v1/reports/ui/';
  const html = fs.readFileSync(dir + 'index.html', 'utf8').replace('</head>',
    '<meta name="portal-base" content="/municity/signalements"><meta name="portal-csrf" content="csrf"><meta name="portal-staff" content="false"></head>');
  const created = [];
  const ui = page(t, dir + 'reports.js', html, async (url, req) => {
    assert.equal(req.headers['X-CSRF-Token'], 'csrf');
    if (req.method === 'POST') {
      const report = {id:'r-1', ...JSON.parse(req.body), status:'SIGNALE', priority:'NORMALE', hasPhoto:false};
      created.push(report);
      return Response.json(report, {status:201});
    }
    return Response.json(created);
  });
  await settle();
  ui.el('report-form').querySelector('[name="description"]').value = 'Trou dans la route';
  ui.el('report-form').querySelector('[name="latitude"]').value = '33.89';
  ui.el('report-form').querySelector('[name="longitude"]').value = '-5.55';
  await ui.submit('report-form');
  assert.equal(created[0].latitude, 33.89);
  assert.match(ui.el('reports').textContent, /SIGNALE/);
});

test('signalements shows priority and lets a technician qualify a report', async t => {
  const dir = 'services/report-service/src/main/resources/static/api/v1/reports/ui/';
  const html = fs.readFileSync(dir + 'index.html', 'utf8').replace('</head>',
    '<meta name="portal-base" content="/municity/signalements"><meta name="portal-csrf" content="csrf"><meta name="portal-staff" content="true"></head>');
  let status = 'SIGNALE';
  const ui = page(t, dir + 'reports.js', html, async (url, req) => {
    if (req.method === 'POST') {
      assert.match(url, /\/qualify$/);
      status = 'QUALIFIE';
      return Response.json({status});
    }
    return Response.json([{id:'r-2', category:'VOIRIE', description:'Chaussée effondrée',
      status, priority:'URGENTE', latitude:33, longitude:-5, hasPhoto:true}]);
  });
  await settle();
  assert.equal(ui.el('new').hidden, true);
  assert.match(ui.el('reports').textContent, /Urgent/);
  assert.equal(ui.el('reports').querySelector('a').getAttribute('href'), '/municity/signalements/r-2/photo');
  await ui.click('#reports button');
  assert.equal(status, 'QUALIFIE');
  assert.match(ui.el('reports').textContent, /QUALIFIE/);
});

test('signalements refreshes the staff list when an urgent WebSocket alert arrives', async t => {
  const previous = global.WebSocket;
  class Socket {
    constructor(url) { this.url = url; this.handlers = {}; Socket.last = this; }
    addEventListener(type, handler) { this.handlers[type] = handler; }
  }
  global.WebSocket = Socket;
  t.after(() => { global.WebSocket = previous; });
  const dir = 'services/report-service/src/main/resources/static/api/v1/reports/ui/';
  const html = fs.readFileSync(dir + 'index.html', 'utf8').replace('</head>',
    '<meta name="portal-base" content="/municity/signalements"><meta name="portal-csrf" content="secret"><meta name="portal-staff" content="true"></head>');
  let reads = 0;
  const ui = page(t, dir + 'reports.js', html, async () => { reads++; return Response.json([]); });
  await settle();
  assert.match(Socket.last.url, /\/ws\/signalements\?csrf=secret$/);
  Socket.last.handlers.message({data: '{"type":"urgent"}'});
  await settle();
  assert.equal(reads, 2);
  assert.match(ui.el('message').textContent, /urgent/);
});

test('payments validate fields, retain the retry key after an outage and link the issued receipt', async t => {
  const posts = [];
  const receipt = {paymentId:'ref/24', receiptNumber:'Q-1', referenceId:'AV-1', amount:12, method:'CASH', status:'PAID'};
  let list = [];
  const ui = service(t, 'payment', 'payments', async (url, req) => {
    if (req.method !== 'POST') return Response.json(list);
    posts.push(req);
    if (posts.length === 1) throw new Error('offline');
    if (posts.length === 2) return Response.json({message:'Conflit'}, {status:409});
    list = [receipt];
    return Response.json(receipt);
  });
  await settle();
  assert.match(ui.el('payments-list').textContent, /Aucun encaissement/);
  await ui.submit('payment-form');
  assert.equal(ui.el('referenceId').getAttribute('aria-invalid'), 'true');
  ui.el('referenceId').value = ' AV-1 ';
  ui.el('citizenId').value = 'cit-1';
  await ui.submit('payment-form');
  assert.equal(ui.el('feedback').getAttribute('role'), 'alert');
  await ui.submit('payment-form');
  assert.equal(ui.el('feedback').textContent, 'Conflit');
  await ui.submit('payment-form');
  assert.equal(posts.length, 3);
  assert.equal(posts[0].headers['Idempotency-Key'], posts[1].headers['Idempotency-Key']);
  assert.notEqual(posts[1].headers['Idempotency-Key'], posts[2].headers['Idempotency-Key']);
  assert.equal(JSON.parse(posts[2].body).referenceId, 'AV-1');
  assert.equal(ui.el('payments-list').querySelector('a').pathname, '/api/v1/payments/ref%2F24/receipt.pdf');
  await ui.click('#lang-toggle');
  assert.match(ui.el('payments-list').textContent, /Receipt available/);
});

test('taxes validate and submit an assessment, issue notices and display details', async t => {
  const notice = {id:'n/1', reference:'AV-1', fiscalYear:2026, status:'OVERDUE', totalAmountMad:12, dueDate:'2026-01-01'};
  const assets = [];
  let notices = [];
  const ui = service(t, 'tax', 'taxes', async (url, req) => {
    if (url.endsWith('/issue')) {
      assert.deepEqual(JSON.parse(req.body), {fiscalYear:2026});
      notices = [notice];
      return Response.json({createdCount:1, existingCount:0});
    }
    if (url.endsWith('/assets')) {
      if (req.method === 'POST') assets.push({...JSON.parse(req.body), reference:'A-1'});
      return Response.json(assets);
    }
    return Response.json(url.endsWith('/notices') ? notices : notice);
  });
  await settle();
  assert.match(ui.el('notices-list').textContent, /Aucun avis/);
  await ui.click('#notices-list a');
  await ui.submit('asset-form');
  assert.equal(ui.el('taxBaseMad').getAttribute('aria-invalid'), 'true');
  for (const [id, value] of Object.entries({citizenId:'c1', householdId:'h1', label:'Magasin', taxBaseMad:'120',ratePercent:'10'})) ui.el(id).value = value;
  await ui.submit('asset-form');
  assert.equal(assets[0].taxBaseMad, 120);
  assert.match(ui.el('assets-tbody').textContent, /Magasin/);
  await ui.click('#issue-year-btn');
  assert.match(ui.el('notices-list').textContent, /En retard/);
  await ui.click('#notices-list button');
  assert.match(ui.el('detail-content').textContent, /AV-1/);
  await ui.click('#close-detail');
  assert.ok(ui.el('notice-detail').classList.contains('hidden'));
  await ui.click('#lang-toggle');
  assert.match(ui.el('notices-list').textContent, /Overdue/);
});

for (const [module, route] of [['tax','taxes'], ['payment','payments']]) {
  test(route + ' reports forbidden, failed and offline requests', async t => {
    let status = 403;
    const ui = service(t, module, route, async () => {
      if (status === 0) throw new Error('offline');
      return new Response('', {status});
    });
    await settle();
    assert.match(ui.el('feedback').textContent, /connecter/);
    for (status of [500, 0]) {
      await ui.click('#lang-toggle');
      assert.equal(ui.el('feedback').getAttribute('role'), 'alert');
    }
  });
}

test('notifications page, mark as read and refresh on socket messages', async t => {
  let socket;
  class Socket extends EventTarget {
    constructor(url) { super(); this.url = url; socket = this; }
  }
  const original = global.WebSocket;
  global.WebSocket = Socket;
  t.after(() => { global.WebSocket = original; });
  let read = false;
  let failure = false;
  const ui = page(t, 'services/notification-service/src/main/webapp/components/notifications/notifications-widget.js',
    '<main id="slot"></main>', async (url, options) => {
      if (failure) return new Response('', {status:503});
      if (options.method === 'POST') {
        assert.equal(url, '/api/v1/notifications/a%2Fb/read');
        read = true;
        return new Response(null, {status:204});
      }
      const items = url.includes('page=1') ? [] : [{id:'a/b',read,subject:'Dossier',createdAt:'2026-01-01'}];
      return Response.json({items, totalItems:2, unreadCount:read ? 0 : 1});
    });
  const host = ui.el('slot');
  let unread;
  await window.MuniCityNotifications.mount(host, {size:1, onUnreadChange:n => { unread = n; }});
  assert.equal(socket.url, 'wss://portal.example.test/ws/notifications');
  assert.equal(unread, 1);
  await ui.click('article button');
  assert.equal(unread, 0);
  await ui.click('.mc-notif-pager button:last-child');
  assert.match(host.textContent, /Aucune notification/);
  await ui.click('.mc-notif-pager button');
  assert.match(host.textContent, /Dossier/);
  socket.dispatchEvent(new MessageEvent('message', {data:'invalid'}));
  failure = true;
  socket.dispatchEvent(new MessageEvent('message', {data:'{"subject":"Décision"}'}));
  await settle();
  assert.match(host.textContent, /Nouvelle notification : Décision/);
  assert.match(host.textContent, /Service indisponible/);
});
