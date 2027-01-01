(() => {
  const portalBase = document.querySelector('meta[name="portal-base"]')?.content;
  const apiBase = portalBase || '/api/v1';
  const csrf = document.querySelector('meta[name="portal-csrf"]')?.content;
  if (document.querySelector('meta[name="portal-write"]')?.content === 'false') {
    document.getElementById('asset-form').closest('.panel').hidden = true;
  }
  const I18N = {
    fr: {
      'header.context': 'Fiscalité locale',
      'hero.kicker': 'TAXES LOCALES',
      'hero.title': 'Assiettes et avis de taxes',
      'hero.subtitle': 'Consultez vos avis d’imposition annuels et suivez les assiettes déclarées en dirhams marocains.',
      'notices.heading': 'Avis de taxes',
      'notices.unit': 'Montants en MAD',
      'notices.emptyTitle': 'Aucun avis émis',
      'notices.emptyText': 'Aucun avis de taxe n’est disponible pour votre compte actuellement.',
      'notices.refresh': 'Actualiser les avis',
      'notices.consult': 'Consulter l’avis',
      'notices.due': 'Échéance le ',
      'notices.year': 'Exercice ',
      'detail.heading': 'Détail de l’avis',
      'detail.close': 'Fermer',
      'assets.heading': 'Assiettes fiscales',
      'assets.scope': 'Biens, activités commerciales et enseignes',
      'assets.tableCaption': 'Assiettes fiscales enregistrées',
      'form.citizenId': 'Identifiant citoyen',
      'form.citizenIdHint': 'Référence opaque du contribuable (ex. cit-42)',
      'form.householdId': 'Identifiant foyer',
      'form.householdIdHint': 'Référence du foyer fiscal (ex. foy-42)',
      'form.assetType': 'Catégorie d’assiette',
      'form.label': 'Désignation',
      'form.taxBase': 'Base imposable (MAD)',
      'form.rate': 'Taux (%)',
      'form.submit': 'Enregistrer l’assiette',
      'form.sending': 'Envoi en cours…',
      'form.issue': 'Émettre les avis 2026',
      'table.ref': 'Référence',
      'table.type': 'Catégorie',
      'table.label': 'Désignation',
      'table.base': 'Base (MAD)',
      'table.rate': 'Taux (%)',
      'type.PROPERTY': 'Bien imposable',
      'type.COMMERCIAL_ACTIVITY': 'Activité commerciale',
      'type.SIGNAGE': 'Enseigne',
      'status.TO_PAY': 'À régler',
      'status.OVERDUE': 'En retard',
      'status.PAID': 'Payé',
      'status.CANCELLED': 'Annulé',
      'msg.unavailable': 'Service indisponible. Veuillez réessayer ultérieurement.',
      'msg.required': 'Ce champ est obligatoire.',
    },
    en: {
      'header.context': 'Local Taxes',
      'hero.kicker': 'LOCAL TAXES',
      'hero.title': 'Tax assessments & notices',
      'hero.subtitle': 'Review your annual tax notices and manage declared tax bases in Moroccan dirhams (MAD).',
      'notices.heading': 'Tax notices',
      'notices.unit': 'Amounts in MAD',
      'notices.emptyTitle': 'No tax notice issued',
      'notices.emptyText': 'There are currently no tax notices available for your account.',
      'notices.refresh': 'Refresh notices',
      'notices.consult': 'View notice',
      'notices.due': 'Due on ',
      'notices.year': 'Fiscal year ',
      'detail.heading': 'Notice details',
      'detail.close': 'Close',
      'assets.heading': 'Tax bases',
      'assets.scope': 'Properties, commercial activities, and signage',
      'assets.tableCaption': 'Registered tax bases',
      'form.citizenId': 'Citizen ID',
      'form.citizenIdHint': 'Opaque taxpayer reference (e.g. cit-42)',
      'form.householdId': 'Household ID',
      'form.householdIdHint': 'Tax household reference (e.g. foy-42)',
      'form.assetType': 'Category',
      'form.label': 'Label',
      'form.taxBase': 'Taxable base (MAD)',
      'form.rate': 'Rate (%)',
      'form.submit': 'Save tax base',
      'form.sending': 'Sending…',
      'form.issue': 'Issue 2026 notices',
      'table.ref': 'Reference',
      'table.type': 'Category',
      'table.label': 'Label',
      'table.base': 'Base (MAD)',
      'table.rate': 'Rate (%)',
      'type.PROPERTY': 'Property',
      'type.COMMERCIAL_ACTIVITY': 'Commercial activity',
      'type.SIGNAGE': 'Signage',
      'status.TO_PAY': 'Due',
      'status.OVERDUE': 'Overdue',
      'status.PAID': 'Paid',
      'status.CANCELLED': 'Cancelled',
      'msg.unavailable': 'Service unavailable. Please try again later.',
      'msg.required': 'This field is required.',
    },
  };

  let lang = 'fr';
  const t = (key) => (I18N[lang] && I18N[lang][key]) || key;

  function applyI18n() {
    document.documentElement.lang = lang;
    document.getElementById('lang-toggle').textContent = lang === 'fr' ? 'EN' : 'FR';
    document.querySelectorAll('[data-i18n]').forEach((el) => {
      el.textContent = t(el.dataset.i18n);
    });
  }

  function showFeedback(kind, message) {
    const box = document.getElementById('feedback');
    box.className = 'notice ' + (kind === 'error' ? 'error' : kind === 'success' ? 'success' : '');
    box.setAttribute('role', kind === 'error' ? 'alert' : 'status');
    box.textContent = message;
  }

  function clearFeedback() {
    const box = document.getElementById('feedback');
    box.className = 'notice hidden';
    box.textContent = '';
  }

  function formatMad(value) {
    return Number(value).toFixed(2).replace('.', ',') + ' MAD';
  }

  function renderNotices(notices) {
    const container = document.getElementById('notices-list');
    container.replaceChildren();
    if (!notices || notices.length === 0) {
      const empty = document.createElement('div');
      empty.className = 'empty';
      const title = document.createElement('h3');
      title.textContent = t('notices.emptyTitle');
      const desc = document.createElement('p');
      desc.textContent = t('notices.emptyText');
      const link = document.createElement('a');
      link.href = '#';
      link.textContent = t('notices.refresh');
      link.addEventListener('click', (e) => {
        e.preventDefault();
        return loadData();
      });
      empty.append(title, desc, link);
      container.appendChild(empty);
      return;
    }

    notices.forEach((n) => {
      const article = document.createElement('article');
      article.setAttribute('aria-labelledby', 'notice-' + n.id);

      const detail = document.createElement('div');
      detail.className = 'detail';
      detail.id = 'notice-' + n.id;

      const left = document.createElement('div');
      const h3 = document.createElement('h3');
      h3.textContent = n.reference;
      const yearLine = document.createElement('span');
      yearLine.textContent = t('notices.year') + n.fiscalYear;
      left.append(h3, yearLine);

      const right = document.createElement('div');
      const amount = document.createElement('strong');
      amount.textContent = formatMad(n.totalAmountMad);
      const due = document.createElement('span');
      due.textContent = t('notices.due') + n.dueDate;
      right.append(amount, due);

      detail.append(left, right);

      const state = document.createElement('span');
      state.className = 'state-label' + (n.status === 'OVERDUE' ? ' state-overdue' : '');
      state.textContent = t('status.' + n.status);

      const btn = document.createElement('button');
      btn.type = 'button';
      btn.className = 'mc-action';
      btn.textContent = t('notices.consult');
      btn.setAttribute('aria-describedby', 'notice-' + n.id);
      btn.addEventListener('click', () => openNoticeDetail(n.id));

      article.append(detail, state, btn);
      container.appendChild(article);
    });
  }

  function renderAssets(assets) {
    const tbody = document.getElementById('assets-tbody');
    tbody.replaceChildren();
    (assets || []).forEach((a) => {
      const tr = document.createElement('tr');
      const tdRef = document.createElement('td');
      tdRef.className = 'mono';
      tdRef.textContent = a.reference;
      const tdType = document.createElement('td');
      tdType.textContent = t('type.' + a.assetType);
      const tdLabel = document.createElement('td');
      tdLabel.textContent = a.label;
      const tdBase = document.createElement('td');
      tdBase.className = 'num';
      tdBase.textContent = Number(a.taxBaseMad).toFixed(2);
      const tdRate = document.createElement('td');
      tdRate.className = 'num';
      tdRate.textContent = Number(a.ratePercent).toFixed(2);
      tr.append(tdRef, tdType, tdLabel, tdBase, tdRate);
      tbody.appendChild(tr);
    });
  }

  async function openNoticeDetail(id) {
    try {
      const res = await fetch(apiBase + '/taxes/notices/' + encodeURIComponent(id), { credentials: 'same-origin' });
      if (!res.ok) {
        const err = await res.json().catch(() => ({}));
        showFeedback('error', err.message || t('msg.unavailable'));
        return;
      }
      const n = await res.json();
      const box = document.getElementById('notice-detail');
      const content = document.getElementById('detail-content');
      content.replaceChildren();
      const p1 = document.createElement('p');
      p1.textContent = n.reference + ' · ' + t('notices.year') + n.fiscalYear + ' · ' + t('status.' + n.status);
      const p2 = document.createElement('p');
      p2.textContent = formatMad(n.totalAmountMad) + ' — ' + t('notices.due') + n.dueDate;
      content.append(p1, p2);
      box.classList.remove('hidden');
    } catch {
      showFeedback('error', t('msg.unavailable'));
    }
  }

  async function loadData() {
    clearFeedback();
    try {
      const [noticesRes, assetsRes] = await Promise.all([
        fetch(apiBase + '/taxes/notices', { credentials: 'same-origin' }),
        fetch(apiBase + '/taxes/assets', { credentials: 'same-origin' }),
      ]);
      if (noticesRes.status === 401 || noticesRes.status === 403) {
        const err = await noticesRes.json().catch(() => ({}));
        showFeedback('info', err.message || 'Veuillez vous connecter via le portail MuniCity.');
        renderNotices([]);
        renderAssets([]);
        return;
      }
      if (!noticesRes.ok || !assetsRes.ok) {
        showFeedback('error', t('msg.unavailable'));
        return;
      }
      renderNotices(await noticesRes.json());
      renderAssets(await assetsRes.json());
    } catch {
      showFeedback('error', t('msg.unavailable'));
    }
  }

  document.getElementById('lang-toggle').addEventListener('click', () => {
    lang = lang === 'fr' ? 'en' : 'fr';
    applyI18n();
    return loadData();
  });

  document.getElementById('close-detail').addEventListener('click', () => {
    document.getElementById('notice-detail').classList.add('hidden');
  });

  document.getElementById('asset-form').addEventListener('submit', async (e) => {
    e.preventDefault();
    clearFeedback();
    const form = e.currentTarget;
    let valid = true;
    ['citizenId', 'householdId', 'label', 'taxBaseMad', 'ratePercent'].forEach((id) => {
      const input = document.getElementById(id);
      const errEl = document.getElementById('err-' + id);
      if (!input.value || !input.checkValidity()) {
        input.setAttribute('aria-invalid', 'true');
        errEl.textContent = input.validationMessage || t('msg.required');
        errEl.classList.remove('hidden');
        valid = false;
      } else {
        input.removeAttribute('aria-invalid');
        errEl.classList.add('hidden');
      }
    });
    if (!valid) return;

    const submitBtn = document.getElementById('save-asset-btn');
    submitBtn.disabled = true;
    submitBtn.textContent = t('form.sending');
    try {
      const res = await fetch(apiBase + '/taxes/assets', {
        method: 'POST',
        credentials: 'same-origin',
        headers: { 'Content-Type': 'application/json', ...(csrf && { 'X-CSRF-Token': csrf }) },
        body: JSON.stringify({
          citizenId: form.elements.namedItem('citizenId').value.trim(),
          householdId: form.elements.namedItem('householdId').value.trim(),
          assetType: form.elements.namedItem('assetType').value,
          label: form.elements.namedItem('label').value.trim(),
          taxBaseMad: Number(form.elements.namedItem('taxBaseMad').value),
          ratePercent: Number(form.elements.namedItem('ratePercent').value),
        }),
      });
      if (!res.ok) {
        const err = await res.json().catch(() => ({}));
        showFeedback('error', err.message || t('msg.unavailable'));
      } else {
        showFeedback('success', 'Assiette fiscale enregistrée.');
        form.reset();
        await loadData();
      }
    } catch {
      showFeedback('error', t('msg.unavailable'));
    } finally {
      submitBtn.disabled = false;
      submitBtn.textContent = t('form.submit');
    }
  });

  document.getElementById('issue-year-btn').addEventListener('click', async () => {
    clearFeedback();
    const btn = document.getElementById('issue-year-btn');
    btn.disabled = true;
    btn.textContent = t('form.sending');
    try {
      const res = await fetch(apiBase + '/taxes/notices/issue', {
        method: 'POST',
        credentials: 'same-origin',
        headers: { 'Content-Type': 'application/json', ...(csrf && { 'X-CSRF-Token': csrf }) },
        body: JSON.stringify({ fiscalYear: 2026 }),
      });
      if (!res.ok) {
        const err = await res.json().catch(() => ({}));
        showFeedback('error', err.message || t('msg.unavailable'));
      } else {
        const data = await res.json();
        showFeedback('success', `Émission 2026 : ${data.createdCount} créé(s), ${data.existingCount} déjà émis.`);
        await loadData();
      }
    } catch {
      showFeedback('error', t('msg.unavailable'));
    } finally {
      btn.disabled = false;
      btn.textContent = t('form.issue');
    }
  });

  applyI18n();
  void loadData();
})();

