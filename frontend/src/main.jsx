import React, { useEffect, useMemo, useState } from 'react';
import { createRoot } from 'react-dom/client';
import './styles.css';

const portal = '/municity';
const host = document.getElementById('root');
const settings = host.dataset;
const integrated = settings.portal === 'true';
const has = key => settings[key] === 'true';

const copy = {
  fr: {
    utility: 'Portail des services communaux', help: 'Besoin d’aide ?', home: 'Accueil', catalog: 'Démarches',
    requests: 'Mes demandes', appointments: 'Rendez-vous', reports: 'Signalements', login: 'Mon espace', signIn: 'Se connecter', logout: 'Déconnexion', more: 'Plus de services',
    deposit: 'Déposer une demande', history: 'Mon historique', decisions: 'Décisions', attachments: 'Pièces justificatives',
    taxes: 'Fiscalité', payments: 'Paiements', verify: 'Vérifier un document', instruction: 'Instruction', delivery: 'Délivrance',
    deadlines: 'Délais', admin: 'Administration', completeness: 'Complétude',
    badge: 'Votre commune, plus proche de vous', heroTitle: 'Vos démarches, en toute simplicité.',
    heroText: 'Un espace clair pour découvrir les services de la commune, déposer vos demandes et suivre chaque étape à votre rythme.',
    explore: 'Explorer les démarches', follow: 'Suivre une demande', heroNote: 'Un service accessible, à chaque étape',
    heroNoteText: 'Des informations utiles, des délais visibles et un suivi depuis votre espace personnel.',
    quickTitle: 'Que souhaitez-vous faire ?', quickLead: 'Accédez directement aux services les plus utiles.',
    q1: 'Préparer une démarche', q1text: 'Consultez les pièces, les frais et les délais avant de commencer.',
    q2: 'Déposer un dossier', q2text: 'Envoyez votre demande en ligne, étape par étape.',
    q3: 'Signaler un problème', q3text: 'Faites remonter un problème dans votre quartier.',
    q4: 'Prendre rendez-vous', q4text: 'Choisissez un créneau pour votre passage au guichet.',
    discover: 'Découvrir', start: 'Commencer', report: 'Signaler', book: 'Réserver',
    featureEyebrow: 'Des services pensés pour vous', featureTitle: 'La commune à votre portée.',
    featureText: 'Des démarches compréhensibles et un parcours qui vous indique toujours la prochaine étape.',
    step1: 'Choisissez un service', step1text: 'Retrouvez les informations avant de déposer votre dossier.',
    step2: 'Complétez votre demande', step2text: 'Ajoutez vos informations et les pièces demandées.',
    step3: 'Suivez son avancement', step3text: 'Consultez les décisions et vos documents depuis votre espace.',
    catalogEyebrow: 'Services municipaux', catalogTitle: 'Toutes les démarches',
    catalogLead: 'Trouvez la bonne démarche et préparez votre dossier en connaissant les pièces, les frais et les délais.',
    search: 'Rechercher une démarche', searchPlaceholder: 'Ex. acte de naissance, permis…', all: 'Tous',
    results: 'démarches trouvées', result: 'démarche trouvée', days: 'jours', free: 'Gratuit', details: 'Voir la fiche',
    noResults: 'Aucune démarche trouvée. Essayez un autre terme ou service.',
    loadError: 'Le catalogue est momentanément indisponible.', retry: 'Réessayer',
    viewAll: 'Voir toutes les démarches', footerText: 'Des services communaux plus simples et plus proches.',
    privacy: 'Vos données restent protégées dans votre espace personnel.', menu: 'Ouvrir le menu',
  },
  en: {
    utility: 'Municipal services portal', help: 'Need help?', home: 'Home', catalog: 'Services',
    requests: 'My applications', appointments: 'Appointments', reports: 'Reports', login: 'My account', signIn: 'Sign in', logout: 'Sign out', more: 'More services',
    deposit: 'Submit an application', history: 'My history', decisions: 'Decisions', attachments: 'Supporting documents',
    taxes: 'Taxes', payments: 'Payments', verify: 'Verify a document', instruction: 'Case review', delivery: 'Delivery',
    deadlines: 'Deadlines', admin: 'Administration', completeness: 'Completeness',
    badge: 'Your municipality, closer to you', heroTitle: 'Municipal services, made simple.',
    heroText: 'A clear place to discover local services, submit applications and follow every step at your own pace.',
    explore: 'Explore services', follow: 'Track an application', heroNote: 'Support at every step',
    heroNoteText: 'Useful information, clear processing times and updates in your personal space.',
    quickTitle: 'What would you like to do?', quickLead: 'Go straight to the services you need.',
    q1: 'Explore a service', q1text: 'Check documents, fees and processing times before you start.',
    q2: 'Submit an application', q2text: 'Send your request online, one step at a time.',
    q3: 'Report an issue', q3text: 'Tell your municipality about a problem in your neighbourhood.',
    q4: 'Book an appointment', q4text: 'Choose a time to visit the municipal desk.',
    discover: 'Explore', start: 'Start', report: 'Report', book: 'Book',
    featureEyebrow: 'Services designed around you', featureTitle: 'Your municipality within reach.',
    featureText: 'Clear information and a process that always shows you the next step.',
    step1: 'Choose a service', step1text: 'Find the information you need before applying.',
    step2: 'Complete your request', step2text: 'Add your details and required documents.',
    step3: 'Follow its progress', step3text: 'Find decisions and documents in your personal space.',
    catalogEyebrow: 'Municipal services', catalogTitle: 'All services',
    catalogLead: 'Find the right service and prepare with the required documents, fees and processing times.',
    search: 'Search services', searchPlaceholder: 'E.g. birth certificate, permit…', all: 'All',
    results: 'services found', result: 'service found', days: 'days', free: 'Free', details: 'View details',
    noResults: 'No matching services. Try another search or category.',
    loadError: 'The service catalog is temporarily unavailable.', retry: 'Try again',
    viewAll: 'View all services', footerText: 'Municipal services made simpler and closer.',
    privacy: 'Your data stays protected in your personal space.', menu: 'Open menu',
  },
};

function Icon({ name, size = 22 }) {
  const paths = {
    arrow: <><path d="M4 12h15"/><path d="m13 6 6 6-6 6"/></>,
    file: <><path d="M7 3h7l5 5v13H7a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2Z"/><path d="M14 3v6h5M9 14h6M9 18h6"/></>,
    send: <><path d="m3 11 18-8-8 18-2-8-8-2Z"/><path d="m11 13 5-5"/></>,
    pin: <><path d="M20 10c0 5-8 11-8 11S4 15 4 10a8 8 0 1 1 16 0Z"/><circle cx="12" cy="10" r="2.5"/></>,
    calendar: <><rect x="3" y="5" width="18" height="16" rx="2"/><path d="M7 3v4M17 3v4M3 10h18M8 15h3"/></>,
    search: <><circle cx="10.8" cy="10.8" r="6.8"/><path d="m16 16 5 5"/></>,
    shield: <><path d="M12 2 4 5v6c0 5 3 8 8 11 5-3 8-6 8-11V5l-8-3Z"/><path d="m9 12 2 2 4-4"/></>,
    menu: <><path d="M4 7h16M4 12h16M4 17h16"/></>,
    close: <><path d="M5 5 19 19M19 5 5 19"/></>,
    clock: <><circle cx="12" cy="12" r="9"/><path d="M12 7v5l3 2"/></>,
    check: <><path d="m5 12 4 4L19 6"/></>,
  };
  return <svg width={size} height={size} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">{paths[name]}</svg>;
}

function Brand() {
  return <a className="brand" href="#/" aria-label="MuniCity — accueil">
    <span className="brand-symbol" aria-hidden="true"><span className="brand-arch" /></span>
    <span className="brand-name">Muni<span>City</span><small>Portail communal</small></span>
  </a>;
}

function App() {
  const [lang, setLang] = useState(() => integrated ? (settings.lang === 'en' ? 'en' : 'fr') : (localStorage.getItem('municity-lang') === 'en' ? 'en' : 'fr'));
  const [page, setPage] = useState(() => location.hash === '#/demarches' ? 'catalog' : 'home');
  const [menuOpen, setMenuOpen] = useState(false);
  const [items, setItems] = useState([]);
  const [catalogState, setCatalogState] = useState('loading');
  const [retry, setRetry] = useState(0);
  const [query, setQuery] = useState('');
  const [service, setService] = useState('all');
  const t = copy[lang];
  const citizen = has('citizen');
  const staff = has('instructor') || has('manager') || has('counter') || has('cashier') || has('admin') || has('technician');
  const canSeeCases = citizen || has('instructor') || has('manager') || has('counter') || has('cashier');
  const canReport = !integrated || (has('reports') && (citizen || has('technician') || has('admin')));
  const canBook = !integrated || (citizen && has('booking'));
  const canDeposit = !integrated || citizen;
  const loginTarget = `${portal}/connexion`;
  const switchLanguage = value => {
    if (integrated) {
      const target = new URL(window.location.href);
      target.searchParams.set('lang', value);
      window.location.assign(target.href);
    } else setLang(value);
  };

  useEffect(() => {
    document.documentElement.lang = lang;
    document.title = `${page === 'catalog' ? t.catalogTitle : t.home} · MuniCity`;
    localStorage.setItem('municity-lang', lang);
  }, [lang, page, t]);

  useEffect(() => {
    const sync = () => { setPage(location.hash === '#/demarches' ? 'catalog' : 'home'); setMenuOpen(false); window.scrollTo(0, 0); };
    addEventListener('hashchange', sync);
    return () => removeEventListener('hashchange', sync);
  }, []);

  useEffect(() => {
    const controller = new AbortController();
    fetch(`${portal}/api/v1/demarches`, { signal: controller.signal, credentials: 'same-origin' })
      .then(response => { if (!response.ok) throw new Error('catalog'); return response.json(); })
      .then(data => { setItems(Array.isArray(data) ? data : []); setCatalogState('ready'); })
      .catch(error => { if (error.name !== 'AbortError') setCatalogState('error'); });
    return () => controller.abort();
  }, [retry]);

  const services = useMemo(() => [...new Set(items.map(item => item.service).filter(Boolean))], [items]);
  const shown = useMemo(() => items.filter(item => {
    const matchesService = service === 'all' || item.service === service;
    const text = `${item.libelle} ${item.service}`.toLocaleLowerCase();
    return matchesService && text.includes(query.toLocaleLowerCase().trim());
  }), [items, service, query]);

  const nav = [
    { label: t.home, href: '#/', active: page === 'home' },
    { label: t.catalog, href: '#/demarches', active: page === 'catalog' },
    ...((canSeeCases || !integrated) ? [{ label: t.requests, href: `${portal}/demandes` }] : []),
    ...(canReport ? [{ label: t.reports, href: `${portal}/signalements/ui/index.html` }] : []),
  ];
  const extraNav = [
    ...(canDeposit ? [{ label: t.deposit, href: `${portal}/depot` }] : []),
    ...(citizen ? [{ label: t.history, href: `${portal}/historique` }] : []),
    ...((citizen || has('manager') || has('instructor')) ? [{ label: t.decisions, href: `${portal}/decisions` }] : []),
    ...(canBook ? [{ label: t.appointments, href: `${portal}/rendez-vous` }] : []),
    ...((has('instructor') || has('counter')) ? [{ label: t.instruction, href: `${portal}/instruction` }] : []),
    ...(has('counter') ? [{ label: t.delivery, href: `${portal}/delivrance` }] : []),
    ...((has('manager') || has('instructor') || has('counter')) ? [{ label: t.deadlines, href: `${portal}/delais` }] : []),
    ...((citizen || has('manager') || has('instructor') || has('counter')) ? [{ label: t.attachments, href: `${portal}/pieces` }] : []),
    ...((has('manager') || has('instructor')) ? [{ label: t.completeness, href: `${portal}/completude` }] : []),
    ...((has('admin') && has('adminAvailable')) ? [{ label: t.admin, href: `${portal}/admin` }] : []),
    ...((has('finance') && (citizen || staff)) ? [{ label: t.taxes, href: `${portal}/finances/taxes/ui/index.html` }] : []),
    ...((has('finance') && (citizen || has('cashier') || has('admin'))) ? [{ label: t.payments, href: `${portal}/finances/payments/ui/index.html` }] : []),
    { label: t.verify, href: `${portal}/verifier` },
  ];
  const roleAction = citizen ? { label: t.deposit, href: `${portal}/depot` }
    : has('instructor') ? { label: t.instruction, href: `${portal}/instruction` }
    : has('manager') ? { label: t.decisions, href: `${portal}/decisions` }
    : has('counter') ? { label: t.delivery, href: `${portal}/delivrance` }
    : has('cashier') ? { label: t.payments, href: `${portal}/finances/payments/ui/index.html` }
    : has('technician') ? { label: t.reports, href: `${portal}/signalements/ui/index.html` }
    : has('admin') ? { label: t.admin, href: `${portal}/admin` }
    : integrated ? { label: t.signIn, href: loginTarget } : { label: t.follow, href: `${portal}/demandes` };

  return <>
    <div className="utility-bar"><div className="container"><span><span className="utility-dot" />{t.utility}</span><a href={`${portal}/`}>{t.help}<Icon name="arrow" size={15}/></a></div></div>
    <header className="site-header">
      <div className="container header-main">
        <Brand />
        <nav className={menuOpen ? 'main-nav open' : 'main-nav'} aria-label={lang === 'fr' ? 'Navigation principale' : 'Main navigation'}>
          {nav.map(link => <a key={link.href} href={link.href} aria-current={link.active ? 'page' : undefined}>{link.label}</a>)}
          <details className="more-menu"><summary>{t.more}</summary><div>{extraNav.map(link => <a key={link.href} href={link.href}>{link.label}</a>)}</div></details>
        </nav>
        <div className="header-actions">
          <div className="language-switch" aria-label={lang === 'fr' ? 'Choisir la langue' : 'Choose language'}>
            <button type="button" aria-pressed={lang === 'fr'} onClick={() => switchLanguage('fr')}>FR</button>
            <button type="button" aria-pressed={lang === 'en'} onClick={() => switchLanguage('en')}>EN</button>
          </div>
          <a className="account-link" href={citizen ? `${portal}/mon-compte` : integrated && !has('connected') ? loginTarget : roleAction.href}><Icon name="shield" size={18}/>{has('connected') || !integrated ? t.login : t.signIn}</a>
          {integrated && has('connected') && <form className="logout-form" action={`${portal}/deconnexion`} method="post"><input type="hidden" name="csrf" value={settings.csrf || ''}/><button type="submit">{t.logout}</button></form>}
          <button className="mobile-menu" type="button" aria-label={menuOpen ? 'Close menu' : t.menu} aria-expanded={menuOpen} onClick={() => setMenuOpen(!menuOpen)}><Icon name={menuOpen ? 'close' : 'menu'}/></button>
        </div>
      </div>
    </header>

    <main id="main-content">
      {page === 'home' ? <>
        <div className="container"><section className="hero">
          <div className="hero-pattern" aria-hidden="true" />
          <div className="hero-copy"><div className="eyebrow light"><span className="eyebrow-line"/>{t.badge}</div>
            <h1>{t.heroTitle}</h1><p>{t.heroText}</p>
            <div className="hero-actions"><a className="button button-light" href="#/demarches">{t.explore}<Icon name="arrow" size={19}/></a><a className="button button-outline" href={roleAction.href}>{roleAction.label}</a></div>
          </div>
          <div className="hero-visual" aria-hidden="true"><div className="visual-sun"/><div className="visual-building"><img src={`${import.meta.env.BASE_URL}annexe.svg`} alt="" /></div><div className="visual-note"><span className="note-icon"><Icon name="check" size={20}/></span><span><strong>{t.heroNote}</strong><small>{t.heroNoteText}</small></span></div></div>
        </section></div>
        <section className="quick-section container"><div className="section-heading"><div><span className="eyebrow">MuniCity · Services</span><h2>{t.quickTitle}</h2><p>{t.quickLead}</p></div><a className="text-link" href="#/demarches">{t.viewAll}<Icon name="arrow" size={18}/></a></div>
          <div className="quick-grid">{[
            { icon:'file', title:t.q1, text:t.q1text, action:t.discover, href:'#/demarches', tone:'green' },
            { icon:'send', title:canDeposit ? t.q2 : t.requests, text:canDeposit ? t.q2text : t.step3text, action:t.start, href:canDeposit ? `${portal}/depot` : canSeeCases ? `${portal}/demandes` : loginTarget, tone:'sand' },
            ...(canReport ? [{ icon:'pin', title:t.q3, text:t.q3text, action:t.report, href:`${portal}/signalements/ui/index.html`, tone:'rose' }] : []),
            ...(canBook ? [{ icon:'calendar', title:t.q4, text:t.q4text, action:t.book, href:`${portal}/rendez-vous`, tone:'blue' }] : []),
          ].map(card => <a className="quick-card" href={card.href} key={card.title}><span className={`quick-icon ${card.tone}`}><Icon name={card.icon} size={26}/></span><h3>{card.title}</h3><p>{card.text}</p><span className="card-action">{card.action}<Icon name="arrow" size={17}/></span></a>)}</div>
        </section>
        <section className="process-section"><div className="container process-layout"><div className="process-intro"><span className="eyebrow">{t.featureEyebrow}</span><h2>{t.featureTitle}</h2><p>{t.featureText}</p><a className="button button-dark" href="#/demarches">{t.explore}<Icon name="arrow" size={18}/></a></div><div className="process-steps">{[[t.step1,t.step1text],[t.step2,t.step2text],[t.step3,t.step3text]].map(([title,text],index) => <div className="process-step" key={title}><span className="step-number">0{index+1}</span><div><h3>{title}</h3><p>{text}</p></div></div>)}</div></div></section>
      </> : <>
        <section className="catalog-hero"><div className="container"><span className="eyebrow light">{t.catalogEyebrow}</span><h1>{t.catalogTitle}</h1><p>{t.catalogLead}</p></div></section>
        <section className="container catalog-content"><div className="catalog-tools"><label className="search-box"><Icon name="search" size={21}/><span className="sr-only">{t.search}</span><input value={query} onChange={event => setQuery(event.target.value)} placeholder={t.searchPlaceholder} /></label></div>
          {catalogState === 'error' ? <div className="catalog-message"><p>{t.loadError}</p><button className="button button-dark" onClick={() => { setCatalogState('loading'); setRetry(retry + 1); }}>{t.retry}</button></div> : catalogState === 'loading' ? <div className="catalog-message" role="status">{lang === 'fr' ? 'Chargement des démarches…' : 'Loading services…'}</div> : <>
            <div className="filters" aria-label={lang === 'fr' ? 'Filtrer par service' : 'Filter by service'}><button className={service === 'all' ? 'active' : ''} onClick={() => setService('all')}>{t.all}</button>{services.map(value => <button key={value} className={service === value ? 'active' : ''} onClick={() => setService(value)}>{value}</button>)}</div>
            <p className="result-count">{shown.length} {shown.length === 1 ? t.result : t.results}</p>
            {shown.length ? <div className="catalog-grid">{shown.map(item => <article className="catalog-card" key={item.code}><div className="catalog-card-top"><span className="catalog-icon"><Icon name="file" size={24}/></span><span className="catalog-service">{item.service}</span></div><h2>{item.libelle}</h2><div className="catalog-meta"><span><Icon name="clock" size={16}/>{item.delaiJours} {t.days}</span><span>{item.gratuite ? t.free : `${Number(item.fraisMad).toLocaleString(lang === 'fr' ? 'fr-FR' : 'en-US')} MAD`}</span></div><a className="catalog-card-link" href={`${portal}/demarches/${encodeURIComponent(item.code)}`}>{t.details}<Icon name="arrow" size={18}/></a></article>)}</div> : <div className="catalog-message">{t.noResults}</div>}
          </>}
        </section>
      </>}
    </main>

    <footer className="site-footer"><div className="container footer-layout"><div><Brand/><p>{t.footerText}</p></div><div className="footer-links"><a href="#/">{t.home}</a><a href="#/demarches">{t.catalog}</a><a href={`${portal}/verifier`}>{lang === 'fr' ? 'Vérifier un document' : 'Verify a document'}</a></div><div className="footer-privacy"><Icon name="shield" size={22}/><span>{t.privacy}</span></div></div><div className="container footer-bottom">© {new Date().getFullYear()} MuniCity</div></footer>
  </>;
}

createRoot(document.getElementById('root')).render(<App />);
