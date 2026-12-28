(() => {
  const portalBase = document.querySelector('meta[name="portal-base"]')?.content;
  const apiBase = portalBase || '/api/v1';
  const csrf = document.querySelector('meta[name="portal-csrf"]')?.content;
  const citizenView = document.querySelector('meta[name="portal-write"]')?.content === 'false';
  if (citizenView) {
    document.getElementById('payment-form-heading').hidden = true;
    document.getElementById('payment-form').closest('.panel').hidden = true;
  }
  const I18N = {
    fr: {
      'header.context': 'Régie municipale',
      'hero.kicker': 'ENCAISSEMENT & QUITTANCES',
      'hero.title': 'Guichet du régisseur',
      'hero.subtitle': 'Encaissez un dossier ou un avis de taxe avec contrôle serveur du montant dû et génération de quittance PDF.',
      'form.heading': 'Nouvel encaissement',
      'form.unit': 'Montants contrôlés en MAD',
      'form.ref': 'Référence dossier / avis',
      'form.refHint': 'Ex. AVIS-2026-0042 ou dem-54',
      'form.citizenId': 'Identifiant citoyen',
      'form.citizenIdHint': 'Référence opaque du contribuable (ex. cit-42)',
      'form.method': 'Mode de paiement',
      'form.submit': 'Encaisser',
      'form.sending': 'Envoi en cours…',
      'method.CASH': 'Espèces au guichet',
      'method.CARD_SIMULATED': 'Carte simulée',
      'method.MOBILE_SIMULATED': 'Paiement mobile simulé',
      'list.heading': 'Encaissements et quittances',
      'list.tz': 'Heure du Maroc',
      'list.emptyTitle': 'Aucun encaissement enregistré',
      'list.emptyText': 'Les encaissements validés et leurs quittances numérotées apparaîtront ici.',
      'list.receiptReady': 'Quittance disponible',
      'list.downloadPdf': 'Télécharger la quittance PDF',
      'msg.required': 'Ce champ est obligatoire.',
      'msg.unavailable': 'Service indisponible. Vérifiez le statut avant toute nouvelle tentative.',
    },
    en: {
      'header.context': 'Municipal Cashier',
      'hero.kicker': 'COLLECTION & RECEIPTS',
      'hero.title': 'Cashier desk',
      'hero.subtitle': 'Collect fees or tax notices with server-side amount verification and numbered PDF receipt generation.',
      'form.heading': 'New payment collection',
      'form.unit': 'Amounts verified in MAD',
      'form.ref': 'File / tax notice reference',
      'form.refHint': 'E.g. AVIS-2026-0042 or dem-54',
      'form.citizenId': 'Citizen ID',
      'form.citizenIdHint': 'Opaque taxpayer reference (e.g. cit-42)',
      'form.method': 'Payment method',
      'form.submit': 'Collect payment',
      'form.sending': 'Sending…',
      'method.CASH': 'Cash at counter',
      'method.CARD_SIMULATED': 'Simulated card',
      'method.MOBILE_SIMULATED': 'Simulated mobile payment',
      'list.heading': 'Payments & receipts',
      'list.tz': 'Morocco time',
      'list.emptyTitle': 'No payment recorded',
      'list.emptyText': 'Validated payments and numbered receipts will appear here.',
      'list.receiptReady': 'Receipt available',
      'list.downloadPdf': 'Download PDF receipt',
      'msg.required': 'This field is required.',
      'msg.unavailable': 'Service unavailable. Check payment status before retrying.',
    },
  };

  if (citizenView) {
    Object.assign(I18N.fr, {
      'header.context': 'Espace citoyen',
      'hero.kicker': 'PAIEMENTS & QUITTANCES',
      'hero.title': 'Mes paiements et quittances',
      'hero.subtitle': 'Consultez vos paiements et téléchargez les quittances disponibles.',
      'list.heading': 'Mes paiements',
      'list.emptyTitle': 'Aucun paiement enregistré',
      'list.emptyText': 'Vos paiements et leurs quittances apparaîtront ici.',
    });
    Object.assign(I18N.en, {
      'header.context': 'Citizen portal',
      'hero.kicker': 'PAYMENTS & RECEIPTS',
      'hero.title': 'My payments and receipts',
      'hero.subtitle': 'Review your payments and download available receipts.',
      'list.heading': 'My payments',
      'list.emptyTitle': 'No payment recorded',
      'list.emptyText': 'Your payments and their receipts will appear here.',
    });
  }

  let lang = 'fr';
  let pendingIdempotencyKey = null;
  const t = (k) => (I18N[lang] && I18N[lang][k]) || k;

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

  function renderPayments(list) {
    const container = document.getElementById('payments-list');
    container.replaceChildren();
    if (!list || list.length === 0) {
      const empty = document.createElement('div');
      empty.className = 'empty';
      const h3 = document.createElement('h3');
      h3.textContent = t('list.emptyTitle');
      const p = document.createElement('p');
      p.textContent = t('list.emptyText');
      empty.append(h3, p);
      container.appendChild(empty);
      return;
    }

    list.forEach((p) => {
      const article = document.createElement('article');
      article.setAttribute('aria-labelledby', 'pay-' + p.paymentId);

      const detail = document.createElement('div');
      detail.className = 'detail';
      detail.id = 'pay-' + p.paymentId;

      const left = document.createElement('div');
      const h3 = document.createElement('h3');
      h3.textContent = p.receiptNumber || p.paymentId;
      const ref = document.createElement('span');
      ref.textContent = p.referenceId + ' · ' + t('method.' + p.method);
      left.append(h3, ref);

      const right = document.createElement('div');
      const amt = document.createElement('strong');
      amt.textContent = Number(p.amount).toFixed(2).replace('.', ',') + ' MAD';
      const cit = document.createElement('span');
      cit.textContent = p.citizenId;
      right.append(amt, cit);

      detail.append(left, right);

      const state = document.createElement('span');
      state.className = 'state-label';
      state.textContent = p.status === 'PAID' ? t('list.receiptReady') : p.status;

      article.append(detail, state);
      if (p.status === 'PAID' && p.receiptNumber) {
        const link = document.createElement('a');
        link.className = 'mc-action';
        link.href = apiBase + '/payments/' + encodeURIComponent(p.paymentId) + '/receipt.pdf';
        link.textContent = t('list.downloadPdf');
        link.setAttribute('aria-describedby', 'pay-' + p.paymentId);
        article.appendChild(link);
      }
      container.appendChild(article);
    });
  }

  async function loadPayments() {
    try {
      const res = await fetch(apiBase + '/payments', { credentials: 'same-origin' });
      if (res.status === 401 || res.status === 403) {
        const err = await res.json().catch(() => ({}));
        showFeedback('info', err.message || 'Veuillez vous connecter via le portail MuniCity.');
        renderPayments([]);
        return;
      }
      if (!res.ok) {
        showFeedback('error', t('msg.unavailable'));
        return;
      }
      renderPayments(await res.json());
    } catch {
      showFeedback('error', t('msg.unavailable'));
    }
  }

  document.getElementById('lang-toggle').addEventListener('click', () => {
    lang = lang === 'fr' ? 'en' : 'fr';
    applyI18n();
    return loadPayments();
  });

  document.getElementById('payment-form').addEventListener('submit', async (e) => {
    e.preventDefault();
    clearFeedback();
    const form = e.currentTarget;
    let valid = true;
    ['referenceId', 'citizenId'].forEach((id) => {
      const input = document.getElementById(id);
      const errEl = document.getElementById('err-' + id);
      if (!input.value.trim()) {
        input.setAttribute('aria-invalid', 'true');
        errEl.textContent = t('msg.required');
        errEl.classList.remove('hidden');
        valid = false;
      } else {
        input.removeAttribute('aria-invalid');
        errEl.classList.add('hidden');
      }
    });
    if (!valid) return;

    if (!pendingIdempotencyKey) {
      pendingIdempotencyKey = crypto.randomUUID();
    }

    const btn = document.getElementById('pay-btn');
    btn.disabled = true;
    btn.textContent = t('form.sending');
    try {
      const res = await fetch(apiBase + '/payments', {
        method: 'POST',
        credentials: 'same-origin',
        headers: {
          'Content-Type': 'application/json', ...(csrf && { 'X-CSRF-Token': csrf }),
          'Idempotency-Key': pendingIdempotencyKey,
        },
        body: JSON.stringify({
          referenceId: form.elements.namedItem('referenceId').value.trim(),
          citizenId: form.elements.namedItem('citizenId').value.trim(),
          method: form.elements.namedItem('method').value,
          currency: 'MAD',
        }),
      });
      if (!res.ok) {
        const err = await res.json().catch(() => ({}));
        showFeedback('error', err.message || t('msg.unavailable'));
        if (res.status === 400 || res.status === 409) {
          pendingIdempotencyKey = null;
        }
      } else {
        const p = await res.json();
        pendingIdempotencyKey = null;
        showFeedback('success', `${t('list.receiptReady')} : ${p.receiptNumber}`);
        form.reset();
        await loadPayments();
      }
    } catch {
      showFeedback('error', t('msg.unavailable'));
    } finally {
      btn.disabled = false;
      btn.textContent = t('form.submit');
    }
  });

  applyI18n();
  void loadPayments();
})();

