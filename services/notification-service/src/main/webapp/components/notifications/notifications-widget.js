(() => {
  /**
   * Monte le composant Notifications B16 dans l'élément hôte fourni par le portail A16.
   * Exemple : MuniCityNotifications.mount(document.getElementById('notif-slot'), { apiBase: '/api/v1/notifications', wsUrl: '/ws/notifications' })
   */
  function mount(hostEl, options = {}) {
    if (!hostEl) return;
    const apiBase = options.apiBase || '/api/v1/notifications';
    const wsPath = options.wsUrl || '/ws/notifications';
    const pageSize = options.size || 10;
    let currentPage = 0;

    const root = document.createElement('section');
    root.className = 'mc-notifications';
    root.setAttribute('aria-label', 'Notifications');

    const announcer = document.createElement('div');
    announcer.className = 'mc-sr-only';
    announcer.setAttribute('aria-live', 'polite');

    const header = document.createElement('div');
    header.className = 'mc-notif-header';
    const h2 = document.createElement('h2');
    h2.textContent = 'Notifications';
    const counter = document.createElement('span');
    counter.className = 'mc-notif-count';
    header.append(h2, counter);

    const listEl = document.createElement('div');
    const pagerEl = document.createElement('div');
    pagerEl.className = 'mc-notif-pager';

    root.append(announcer, header, listEl, pagerEl);
    hostEl.replaceChildren(root);

    function formatCasablanca(iso) {
      if (!iso) return '';
      const d = new Date(iso);
      if (Number.isNaN(d.getTime())) return String(iso);
      return d.toLocaleString('fr-FR', { timeZone: 'Africa/Casablanca' });
    }

    function render(data) {
      counter.textContent = `${data.unreadCount} non lue(s)`;
      if (typeof options.onUnreadChange === 'function') {
        options.onUnreadChange(data.unreadCount);
      }

      listEl.replaceChildren();
      if (!data.items || data.items.length === 0) {
        const empty = document.createElement('div');
        empty.className = 'mc-notif-empty';
        empty.textContent = 'Aucune notification pour le moment.';
        listEl.appendChild(empty);
      } else {
        data.items.forEach((n) => {
          const card = document.createElement('article');
          card.className = 'mc-notif-card';

          const body = document.createElement('div');
          body.className = 'mc-notif-body';
          const h3 = document.createElement('h3');
          h3.textContent = n.subject;
          const meta = document.createElement('div');
          meta.className = 'mc-notif-meta';
          meta.textContent = formatCasablanca(n.createdAt);
          body.append(h3, meta);

          const state = document.createElement('span');
          state.className = n.read ? 'mc-notif-read' : 'mc-notif-unread';
          state.textContent = n.read ? 'Lu' : 'Non lu';

          card.append(body, state);

          if (!n.read) {
            const btn = document.createElement('button');
            btn.type = 'button';
            btn.className = 'mc-notif-btn';
            btn.textContent = 'Marquer comme lu';
            btn.addEventListener('click', async () => {
              btn.disabled = true;
              const res = await fetch(`${apiBase}/${encodeURIComponent(n.id)}/read`, {
                method: 'POST',
                credentials: 'same-origin',
              });
              if (res.ok) {
                await loadPage(currentPage);
              } else {
                btn.disabled = false;
              }
            });
            card.appendChild(btn);
          }
          listEl.appendChild(card);
        });
      }

      pagerEl.replaceChildren();
      const totalPages = Math.max(1, Math.ceil((data.totalItems || 0) / pageSize));
      if (totalPages > 1) {
        const prev = document.createElement('button');
        prev.type = 'button';
        prev.className = 'mc-notif-btn';
        prev.textContent = 'Précédent';
        prev.disabled = currentPage <= 0;
        prev.addEventListener('click', () => loadPage(currentPage - 1));

        const next = document.createElement('button');
        next.type = 'button';
        next.className = 'mc-notif-btn';
        next.textContent = 'Suivant';
        next.disabled = currentPage + 1 >= totalPages;
        next.addEventListener('click', () => loadPage(currentPage + 1));

        pagerEl.append(prev, next);
      }
    }

    async function loadPage(page) {
      currentPage = Math.max(0, page);
      try {
        const res = await fetch(`${apiBase}?page=${currentPage}&size=${pageSize}`, {
          credentials: 'same-origin',
        });
        if (!res.ok) {
          listEl.textContent = 'Service indisponible.';
          return;
        }
        render(await res.json());
      } catch {
        listEl.textContent = 'Service indisponible.';
      }
    }

    function connectWs() {
      if (typeof WebSocket === 'undefined') return;
      const proto = window.location.protocol === 'https:' ? 'wss:' : 'ws:';
      const url = wsPath.startsWith('ws') ? wsPath : `${proto}//${window.location.host}${wsPath}`;
      const ws = new WebSocket(url);
      ws.addEventListener('message', (ev) => {
        try {
          const msg = JSON.parse(ev.data);
          // Jamais de HTML brut : uniquement textContent + annonce polie.
          announcer.textContent = `Nouvelle notification : ${msg.subject || ''}`;
          return loadPage(0);
        } catch {
          // Ignore malformed frame
        }
      });
    }

    connectWs();
    return loadPage(0);
  }

  window.MuniCityNotifications = { mount };
})();

