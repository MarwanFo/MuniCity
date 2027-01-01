const base = document.querySelector('meta[name="portal-base"]').content;
const csrf = document.querySelector('meta[name="portal-csrf"]').content;
const staff = document.querySelector('meta[name="portal-staff"]').content === 'true';
const message = document.querySelector('#message');
const list = document.querySelector('#reports');
if (staff) document.querySelector('#new').hidden = true;
function show(text, error = false) { message.textContent = text; message.className = error ? 'error' : 'success'; }
async function api(path = '', options = {}) {
  const response = await fetch(base + path, { credentials: 'same-origin', ...options,
    headers: { 'X-CSRF-Token': csrf, ...(options.headers || {}) } });
  if (!response.ok) throw new Error('Opération refusée (' + response.status + ')');
  return response.json();
}
async function refresh() {
  try {
    const reports = await api();
    list.replaceChildren();
    if (!reports.length) { list.textContent = 'Aucun signalement.'; return; }
    for (const report of reports) {
      const card = document.createElement('article');
      const title = document.createElement('h3');
      title.textContent = report.category + ' · ' + report.status + (report.priority === 'URGENTE' ? ' · Urgent' : '');
      card.append(title);
      const description = document.createElement('p');
      description.textContent = report.description;
      card.append(description);
      const info = document.createElement('small');
      info.textContent = report.id + ' · ' + report.latitude + ', ' + report.longitude;
      card.append(info);
      if (report.hasPhoto) {
        const photo = document.createElement('p');
        const link = document.createElement('a');
        link.href = base + '/' + report.id + '/photo'; link.textContent = 'Voir la photo';
        photo.append(link); card.append(photo);
      }
      if (staff) {
        const actions = { SIGNALE: ['qualify', 'Qualifier'], QUALIFIE: ['assign', 'Prendre en charge'],
          AFFECTE: ['resolve', 'Résoudre'], RESOLU: ['close', 'Clôturer'] };
        const action = actions[report.status];
        if (action) {
          const button = document.createElement('button'); button.textContent = action[1];
          button.onclick = async () => {
            button.disabled = true;
            try {
              const options = { method: 'POST', headers: { 'Content-Type': 'application/json' },
                body: '{}' };
              await api('/' + report.id + '/' + action[0], options);
              show('Statut mis à jour.'); await refresh();
            } catch (error) { show(error.message, true); button.disabled = false; }
          }; card.append(button);
        }
      }
      list.append(card);
    }
  } catch (error) { show(error.message, true); }
}
document.querySelector('#report-form').addEventListener('submit', async event => {
  event.preventDefault();
  const form = event.currentTarget; const values = new FormData(form);
  const button = form.querySelector('button'); button.disabled = true;
  try {
    const report = await api('', { method: 'POST', headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ category: values.get('category'), description: values.get('description'),
        latitude: Number(values.get('latitude')), longitude: Number(values.get('longitude')), urgent: values.has('urgent') }) });
    const photo = values.get('photo');
    if (photo && photo.size) {
      const body = new FormData(); body.append('file', photo);
      await api('/' + report.id + '/photo', { method: 'POST', body });
    }
    form.reset(); show('Signalement enregistré.'); await refresh();
  } catch (error) { show(error.message, true); }
  finally { button.disabled = false; }
});
void refresh();
if (staff) window.setInterval(() => { void refresh(); }, 10000);
if (staff && typeof WebSocket !== 'undefined') {
  const pageWindow = window;
  const Socket = WebSocket;
  const scheme = pageWindow.location.protocol === 'https:' ? 'wss:' : 'ws:';
  const url = `${scheme}//${pageWindow.location.host}${base.replace(/\/signalements$/, '/ws/signalements')}?csrf=${encodeURIComponent(csrf)}`;
  function connect() {
    if (pageWindow.document.defaultView !== pageWindow) return;
    const socket = new Socket(url);
    socket.addEventListener('message', event => {
      try {
        if (JSON.parse(event.data).type === 'urgent') {
          show('Nouveau signalement urgent.');
          void refresh();
        }
      } catch { /* Ignore unknown frames. */ }
    });
    socket.addEventListener('close', () => pageWindow.setTimeout(connect, 3000));
  }
  connect();
}
