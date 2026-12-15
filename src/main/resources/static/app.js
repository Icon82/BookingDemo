'use strict';
/* Booking Demo: frontend senza framework (vanilla JS, hash routing). Orari sempre nell'ora della sede (Europe/Rome). */

const STATUS = { PENDING: 'In attesa', CONFIRMED: 'Confermata', REJECTED: 'Rifiutata', CANCELLED: 'Annullata' };
const ROLE = { CUSTOMER: 'Cliente', STAFF: 'Reception', ADMIN: 'Amministratore' };
const TYPE = { MEETING_ROOM: 'Sala riunioni', SPORTS_COURT: 'Campo sportivo', STUDIO: 'Studio' };
const DAYS = ['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY'];
const DAY_SHORT = ['L', 'M', 'M', 'G', 'V', 'S', 'D'];
const DEMO_USERS = [
  { email: 'cliente@demo.it', role: 'CUSTOMER', name: 'Anna Ricci', hint: 'Sceglie una risorsa e prenota uno slot libero' },
  { email: 'reception@demo.it', role: 'STAFF', name: 'Marco Esposito', hint: 'Calendario del giorno e approvazione delle richieste' },
  { email: 'admin@demo.it', role: 'ADMIN', name: 'Giulia Ferri', hint: 'Dashboard, risorse, utenti e reset dei dati' },
];
const DEMO_PASSWORD = 'Demo123!';

const state = {
  token: sessionStorage.getItem('bk_token'),
  user: JSON.parse(sessionStorage.getItem('bk_user') || 'null'),
  spaces: null,
  week: {},
  calDate: null,
  listFilter: { status: '', spaceId: '' },
};
const app = document.getElementById('app');
const isStaff = () => state.user && state.user.role !== 'CUSTOMER';
const isAdmin = () => state.user && state.user.role === 'ADMIN';

/* ---------- Utilità ---------- */
const esc = (s) => String(s ?? '').replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
const html = (strings, ...values) => strings.reduce((out, str, i) => {
  const v = values[i - 1];
  const val = v && v.__html !== undefined ? v.__html : Array.isArray(v) ? v.map((x) => (x && x.__html !== undefined ? x.__html : esc(x))).join('') : esc(v);
  return out + val + str;
});
const raw = (s) => ({ __html: s });
const h = (strings, ...values) => raw(html(strings, ...values));

/* Date "locali" della sede: il server manda 2026-12-16T10:00:00 senza fuso, qui si lavora sulle cifre. */
const parse = (iso) => { const [d, t = '00:00'] = iso.split('T'); const [y, m, dd] = d.split('-').map(Number); const [hh, mi] = t.split(':').map(Number); return new Date(y, m - 1, dd, hh, mi); };
const pad = (n) => String(n).padStart(2, '0');
const isoDate = (d) => `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
const isoLocal = (d) => `${isoDate(d)}T${pad(d.getHours())}:${pad(d.getMinutes())}:00`;
const addDays = (d, n) => { const x = new Date(d); x.setDate(x.getDate() + n); return x; };
const hm = (iso) => iso.slice(11, 16);
const fmtDay = (d) => d.toLocaleDateString('it-IT', { weekday: 'long', day: 'numeric', month: 'long' });
const cap = (s) => s.charAt(0).toUpperCase() + s.slice(1);
const fmtShort = (d) => d.toLocaleDateString('it-IT', { day: 'numeric', month: 'short' });
const fmtWhen = (b) => `${fmtDay(parse(b.start))}, ${hm(b.start)}–${hm(b.end)}`;
const fmtStamp = (iso) => parse(iso).toLocaleString('it-IT', { day: '2-digit', month: 'short', hour: '2-digit', minute: '2-digit' });
const euro = (cents) => (cents / 100).toLocaleString('it-IT', { style: 'currency', currency: 'EUR' });
function todayRome() {
  const p = Object.fromEntries(new Intl.DateTimeFormat('en-CA', { timeZone: 'Europe/Rome', year: 'numeric', month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit', hour12: false })
    .formatToParts(new Date()).map((x) => [x.type, x.value]));
  return new Date(+p.year, +p.month - 1, +p.day, +p.hour % 24, +p.minute);
}
const startOfDay = (d) => new Date(d.getFullYear(), d.getMonth(), d.getDate());
const monday = (d) => addDays(startOfDay(d), -((d.getDay() + 6) % 7));
const durationLabel = (min) => (min % 60 === 0 ? `${min / 60} ${min === 60 ? 'ora' : 'ore'}` : min > 60 ? `${Math.floor(min / 60)} h ${min % 60} min` : `${min} min`);

const COLORS = ['#3d7fe0', '#13a36d', '#d6455d', '#8e5be8', '#e3a019', '#1a9bb5', '#c2558f', '#5b6b8c'];
function avatar(id, name) {
  const initials = name.split(' ').map((p) => p[0]).slice(0, 2).join('');
  return h`<span class="avatar" style="background:${COLORS[id % COLORS.length]}" title="${name}">${initials}</span>`;
}
const statusPill = (s) => h`<span class="pill st-${s}">${STATUS[s]}</span>`;
const dot = (color) => h`<span class="dot" style="background:${color}"></span>`;

function toast(msg, err = false) {
  const el = document.getElementById('toast');
  el.textContent = msg;
  el.className = 'show' + (err ? ' err' : '');
  clearTimeout(toast.t);
  toast.t = setTimeout(() => (el.className = ''), 3200);
}

const ICONS = {
  cal: '<path d="M7 2v3M17 2v3M3 9h18M5 5h14a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2z" stroke="currentColor" stroke-width="2" fill="none" stroke-linecap="round"/>',
  dash: '<path d="M3 13h8V3H3zm0 8h8v-6H3zm10 0h8V11h-8zm0-18v6h8V3z"/>',
  list: '<path d="M4 6h16M4 12h16M4 18h10" stroke="currentColor" stroke-width="2" fill="none" stroke-linecap="round"/>',
  check: '<path d="M4 12.5l5 5L20 6.5" stroke="currentColor" stroke-width="2.4" fill="none" stroke-linecap="round" stroke-linejoin="round"/>',
  mail: '<path d="M3 6h18v12H3z M3 7l9 6 9-6" stroke="currentColor" stroke-width="2" fill="none" stroke-linejoin="round"/>',
  users: '<circle cx="9" cy="8" r="3.5"/><path d="M2 20c0-3.9 3.1-6 7-6s7 2.1 7 6z"/><circle cx="17" cy="9" r="2.5"/><path d="M15.5 14.2c3.3-.4 6.5 1.3 6.5 5.8h-4.5c0-2.4-.7-4.4-2-5.8z"/>',
  space: '<path d="M4 20V8l8-5 8 5v12h-5v-6H9v6z"/>',
  plus: '<path d="M12 5v14M5 12h14" stroke="currentColor" stroke-width="2" fill="none" stroke-linecap="round"/>',
  menu: '<path d="M4 7h16M4 12h16M4 17h16" stroke="currentColor" stroke-width="2" fill="none" stroke-linecap="round"/>',
};
const icon = (n) => raw(`<svg class="ico" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true">${ICONS[n]}</svg>`);

/* ---------- API ---------- */
async function api(path, opts = {}) {
  const res = await fetch('/api' + path, {
    method: opts.method || 'GET',
    headers: { 'Content-Type': 'application/json', ...(state.token ? { Authorization: 'Bearer ' + state.token } : {}) },
    body: opts.body ? JSON.stringify(opts.body) : undefined,
  });
  if (res.status === 401 && state.token) { logout(); throw new Error('Sessione scaduta, accedi di nuovo'); }
  if (res.status === 204) return null;
  if (opts.blob && res.ok) return res.blob();
  const data = await res.json().catch(() => null);
  if (!res.ok) throw new Error(data?.detail || data?.title || 'Errore ' + res.status);
  return data;
}
async function spaces(force = false) {
  if (!state.spaces || force) state.spaces = await api('/spaces');
  return state.spaces;
}

async function login(email, password) {
  const r = await api('/auth/login', { method: 'POST', body: { email, password } });
  state.token = r.token; state.user = r.user; state.spaces = null;
  sessionStorage.setItem('bk_token', r.token);
  sessionStorage.setItem('bk_user', JSON.stringify(r.user));
  const target = r.user.role === 'CUSTOMER' ? '#/book' : '#/calendar';
  if (location.hash === target) route(); else location.hash = target; // hashchange chiama route()
}
function logout() {
  state.token = null; state.user = null; state.spaces = null;
  sessionStorage.removeItem('bk_token'); sessionStorage.removeItem('bk_user');
  closeModal();
  if (location.hash) location.hash = ''; else route();
}

/* ---------- Login ---------- */
function renderLogin() {
  app.innerHTML = html`
  <div class="login">
    <section class="login__brand">
      <div>
        <div class="side__logo" style="padding:0 0 40px">${icon('cal')} Booking Demo</div>
        <h1>Sale, campi e studi <em>prenotati in un clic</em>, senza telefonate.</h1>
        <p>Una demo funzionante di sistema di prenotazione risorse per coworking, centri sportivi e studi: provala con uno dei tre profili.</p>
        <ul class="login__features">
          <li>Calendario a slot con disponibilità in tempo reale</li>
          <li>Regole per risorsa: orari, durata minima e massima, capienza</li>
          <li>Approvazione delle richieste e conferme via email (simulate)</li>
          <li>Nessuna doppia prenotazione, anche con richieste simultanee</li>
          <li>Dashboard di occupazione per la direzione</li>
        </ul>
      </div>
      <div class="login__stack">Java 21 · Spring Boot 4 · Spring Security (JWT) · JPA · H2 · Docker</div>
    </section>
    <section class="login__form">
      <div class="login__card">
        <h2>Entra nella demo</h2>
        <p class="muted" style="margin:0">Scegli un profilo: l'accesso è immediato.</p>
        <div class="demo-users">
          ${DEMO_USERS.map((u, i) => h`
            <button class="demo-user" data-email="${u.email}">
              ${avatar(i + 1, u.name)}
              <span><strong>${ROLE[u.role]} · ${u.name}</strong><small>${u.hint}</small></span>
            </button>`)}
        </div>
        <div class="divider">oppure con email e password</div>
        <form class="form-grid" id="login-form">
          <label class="field">Email<input class="input" name="email" type="email" autocomplete="username" required></label>
          <label class="field">Password<input class="input" name="password" type="password" autocomplete="current-password" required></label>
          <div class="error" id="login-err"></div>
          <button class="btn btn--primary btn--block">Accedi</button>
        </form>
        <p class="note">Password di tutti gli utenti demo: <span class="mono">${DEMO_PASSWORD}</span>. Dati di fantasia, ripristinati ogni notte. Le email non vengono inviate davvero. <a href="/swagger">Documentazione API</a></p>
      </div>
    </section>
  </div>`;
  const err = document.getElementById('login-err');
  const attempt = (e, p) => login(e, p).catch((x) => (err.textContent = x.message));
  app.querySelectorAll('.demo-user').forEach((b) => b.addEventListener('click', () => attempt(b.dataset.email, DEMO_PASSWORD)));
  document.getElementById('login-form').addEventListener('submit', (e) => {
    e.preventDefault();
    const f = new FormData(e.target);
    attempt(f.get('email'), f.get('password'));
  });
}

/* ---------- Layout ---------- */
function shell(active, content) {
  const links = isStaff()
    ? [
      ['#/calendar', 'cal', 'Calendario', 'calendar'],
      ['#/pending', 'check', 'Da approvare', 'pending'],
      ['#/bookings', 'list', 'Prenotazioni', 'bookings'],
      ['#/dashboard', 'dash', 'Dashboard', 'dashboard'],
      isAdmin() && ['#/spaces', 'space', 'Risorse', 'spaces'],
      isAdmin() && ['#/users', 'users', 'Utenti', 'users'],
      isAdmin() && ['#/emails', 'mail', 'Email inviate', 'emails'],
    ]
    : [
      ['#/book', 'plus', 'Prenota', 'book'],
      ['#/mine', 'cal', 'Le mie prenotazioni', 'mine'],
      ['#/emails', 'mail', 'Email ricevute', 'emails'],
    ];
  app.innerHTML = html`
  <div class="topbar"><button id="menu-btn" aria-label="Menu">${icon('menu')}</button><strong>Booking Demo</strong><span></span></div>
  <div class="shell">
    <nav class="side" id="side">
      <div class="side__logo">${icon('cal')} Booking Demo</div>
      ${links.filter(Boolean).map(([href, ic, label, key]) => h`<a href="${href}" class="${key === active ? 'active' : ''}">${icon(ic)}${label}${key === 'pending' ? h`<span class="count" id="pending-count"></span>` : ''}</a>`)}
      <div class="side__user">
        <strong>${state.user.fullName}</strong>${ROLE[state.user.role]}${state.user.company ? ' · ' + state.user.company : ''}
        ${isAdmin() ? h`<button id="reset">Ripristina dati demo</button>` : ''}
        <button id="logout">Esci</button>
      </div>
    </nav>
    <main id="main">${content}</main>
  </div>`;
  document.getElementById('logout').addEventListener('click', logout);
  document.getElementById('menu-btn').addEventListener('click', () => document.getElementById('side').classList.toggle('open'));
  const reset = document.getElementById('reset');
  if (reset) reset.addEventListener('click', () => confirmModal('Ripristinare i dati demo?', 'Tutte le modifiche fatte finora vengono cancellate e i dati tornano allo stato iniziale. Dovrai accedere di nuovo.', 'Ripristina', async () => {
    await api('/admin/reset', { method: 'POST' });
    toast('Dati ripristinati');
    logout();
  }));
  if (isStaff()) api('/bookings/pending').then((p) => { const el = document.getElementById('pending-count'); if (el && p.length) el.textContent = p.length; }).catch(() => {});
  return document.getElementById('main');
}

/* ---------- Modale ---------- */
function openModal(title, body, actions = []) {
  const root = document.getElementById('modal-root');
  root.innerHTML = html`
    <div class="modal" id="modal">
      <div class="modal__box" role="dialog" aria-modal="true" aria-labelledby="modal-title">
        <div class="modal__head"><h2 id="modal-title" style="font-size:17px">${title}</h2><button id="modal-x" aria-label="Chiudi">×</button></div>
        <div class="modal__body">${body}</div>
        ${actions.length ? h`<div class="modal__foot">${actions.map((a, i) => h`<button class="btn ${a.cls || ''}" data-i="${i}">${a.label}</button>`)}</div>` : ''}
      </div>
    </div>`;
  const modal = document.getElementById('modal');
  modal.addEventListener('click', (e) => { if (e.target === modal) closeModal(); });
  document.getElementById('modal-x').addEventListener('click', closeModal);
  modal.querySelectorAll('.modal__foot button').forEach((b) => b.addEventListener('click', async () => {
    const a = actions[+b.dataset.i];
    b.disabled = true;
    try { await a.run(); } catch (x) { toast(x.message, true); b.disabled = false; }
  }));
  document.addEventListener('keydown', escClose);
  modal.querySelector('button').focus();
}
function escClose(e) { if (e.key === 'Escape') closeModal(); }
function closeModal() {
  document.getElementById('modal-root').innerHTML = '';
  document.removeEventListener('keydown', escClose);
}
function confirmModal(title, text, label, run) {
  openModal(title, h`<p style="margin:0">${text}</p>`, [
    { label: 'Annulla', run: async () => closeModal() },
    { label, cls: 'btn--primary', run: async () => { await run(); closeModal(); } },
  ]);
}

/* Dettaglio prenotazione con le azioni consentite al ruolo. */
async function bookingModal(id, onChange) {
  const b = await api('/bookings/' + id);
  const future = parse(b.end) > todayRome();
  const active = b.status === 'PENDING' || b.status === 'CONFIRMED';
  const body = h`
    <div style="display:flex;gap:10px;align-items:center;flex-wrap:wrap">${statusPill(b.status)}<span class="mono muted">${b.code}</span></div>
    <div class="summary"><dl>
      <dt>Risorsa</dt><dd>${dot(b.space.color)} ${b.space.name}</dd>
      <dt>Quando</dt><dd>${fmtWhen(b)}</dd>
      ${isStaff() ? h`<dt>Cliente</dt><dd>${b.customer.fullName}${b.customer.company ? h` <span class="muted">· ${b.customer.company}</span>` : ''}</dd>` : ''}
      <dt>Persone</dt><dd>${b.attendees}</dd>
      <dt>Motivo</dt><dd>${b.purpose || '—'}</dd>
      <dt>Importo</dt><dd>${euro(b.amountCents)} <span class="muted">(indicativo)</span></dd>
      <dt>Creata</dt><dd>${fmtStamp(b.createdAt)}</dd>
      ${b.handledAt ? h`<dt>Gestita</dt><dd>${fmtStamp(b.handledAt)}${b.handledBy ? ' · ' + b.handledBy.fullName : ''}</dd>` : ''}
      ${b.handlingNote ? h`<dt>Nota</dt><dd>${b.handlingNote}</dd>` : ''}
    </dl></div>
    ${active && future ? h`<label class="field">Nota per il cliente (facoltativa)<input class="input" id="note" maxlength="300" placeholder="Compare nell'email inviata al cliente"></label>` : ''}`;
  const note = () => document.getElementById('note')?.value || null;
  const done = (msg) => async () => { closeModal(); toast(msg); onChange && onChange(); };
  const actions = [];
  if (active && future) {
    if (isStaff() && b.status === 'PENDING') {
      actions.push({ label: 'Rifiuta', cls: 'btn--danger', run: async () => { await api(`/bookings/${id}/reject`, { method: 'POST', body: { note: note() } }); await done('Richiesta rifiutata, email inviata al cliente')(); } });
      actions.push({ label: 'Approva', cls: 'btn--accent', run: async () => { await api(`/bookings/${id}/approve`, { method: 'POST', body: { note: note() } }); await done('Prenotazione approvata, email inviata al cliente')(); } });
    }
    actions.unshift({ label: 'Annulla prenotazione', cls: 'btn--danger', run: async () => { await api(`/bookings/${id}/cancel`, { method: 'POST', body: { note: note() } }); await done('Prenotazione annullata')(); } });
    actions.push({ label: 'Aggiungi al calendario (.ics)', run: async () => downloadIcs(b) });
  }
  openModal('Prenotazione', body, actions);
}

async function downloadIcs(b) {
  const blob = await api(`/bookings/${b.id}/ics`, { blob: true });
  const a = document.createElement('a');
  a.href = URL.createObjectURL(blob);
  a.download = b.code + '.ics';
  document.body.append(a);
  a.click();
  a.remove();
  setTimeout(() => URL.revokeObjectURL(a.href), 1000);
}

/* ---------- Cliente: elenco risorse ---------- */
async function renderBook() {
  const main = shell('book', h`<div class="loading">Caricamento…</div>`);
  const list = await spaces(true);
  const filter = state.typeFilter || '';
  main.innerHTML = html`
    <div class="page-head">
      <div><h1>Prenota una risorsa</h1><div class="muted">Hub Partenope · centro servizi immaginario per la demo</div></div>
      <div class="tabs" id="type-tabs">
        ${[['', 'Tutte'], ...Object.entries(TYPE)].map(([k, l]) => h`<button data-t="${k}" class="${k === filter ? 'active' : ''}">${l}</button>`)}
      </div>
    </div>
    <div class="spaces">
      ${list.filter((s) => !filter || s.type === filter).map((s) => h`
        <a class="card space" href="#/book/${s.id}">
          <div class="space__band" style="background:${s.color}"></div>
          <div class="space__body">
            <div style="display:flex;gap:8px;align-items:center;flex-wrap:wrap"><span class="badge">${TYPE[s.type]}</span>${s.requiresApproval ? h`<span class="badge badge--warn">Su approvazione</span>` : h`<span class="badge badge--accent">Conferma immediata</span>`}</div>
            <h3>${s.name}</h3>
            <p>${s.description}</p>
          </div>
          <div class="space__meta">
            <span>Fino a <b>${s.capacity}</b> persone</span>
            <span>Slot da <b>${s.slotMinutes} min</b></span>
            <span><b>${s.openTime.slice(0, 5)}–${s.closeTime.slice(0, 5)}</b> ${openDaysLabel(s.openDays)}</span>
            <span><b>${euro(s.hourlyRateCents)}</b>/ora</span>
          </div>
        </a>`)}
    </div>`;
  main.querySelectorAll('#type-tabs button').forEach((b) => b.addEventListener('click', () => { state.typeFilter = b.dataset.t; renderBook(); }));
}
function openDaysLabel(days) {
  const idx = days.map((d) => DAYS.indexOf(d)).sort();
  if (idx.length === 7) return 'tutti i giorni';
  if (idx.join() === '0,1,2,3,4') return 'lun–ven';
  if (idx.join() === '0,1,2,3,4,5') return 'lun–sab';
  return idx.map((i) => DAY_SHORT[i]).join(' ');
}

/* ---------- Cliente: calendario a slot di una risorsa ---------- */
async function renderSpace(id) {
  const main = shell('book', h`<div class="loading">Caricamento…</div>`);
  const s = (await spaces()).find((x) => x.id === +id) || await api('/spaces/' + id);
  const today = startOfDay(todayRome());
  const from = state.week[id] || today;
  const days = await api(`/spaces/${id}/availability?from=${isoDate(from)}&days=7`);
  const sel = state.selection && state.selection.spaceId === s.id ? state.selection : null;

  const times = days.find((d) => d.open)?.slots.map((x) => x.start.slice(11, 16)) || [];
  const cols = days.length;
  main.innerHTML = html`
    <a class="back" href="#/book">← Tutte le risorse</a>
    <div class="page-head">
      <div><h1 style="display:flex;gap:10px;align-items:center">${dot(s.color)} ${s.name}</h1><div class="muted">${s.location} · fino a ${s.capacity} persone · ${s.requiresApproval ? 'richiede approvazione della reception' : 'conferma immediata'}</div></div>
      <div class="weeknav">
        <button class="btn" id="prev" ${from <= today ? 'disabled' : ''} aria-label="Settimana precedente">←</button>
        <strong>${fmtShort(from)} – ${fmtShort(addDays(from, 6))}</strong>
        <button class="btn" id="next" ${addDays(from, 7) > addDays(today, 30) ? 'disabled' : ''} aria-label="Settimana successiva">→</button>
      </div>
    </div>
    <div class="book">
      <div class="card">
        <div class="grid-wrap">
          <div class="slots" style="grid-template-columns: 52px repeat(${cols}, minmax(70px, 1fr))">
            <div></div>
            ${days.map((d) => { const dd = parse(d.date); return h`<div class="slots__head ${isoDate(dd) === isoDate(today) ? 'today' : ''}">${dd.toLocaleDateString('it-IT', { weekday: 'short' })}<b>${dd.getDate()}</b></div>`; })}
            ${times.map((t, r) => h`
              <div class="slots__time">${t}</div>
              ${days.map((d, c) => {
                if (!d.open) return r === 0 ? h`<div class="closed-col" style="grid-row: span ${times.length}">Chiuso</div>` : '';
                const slot = d.slots[r];
                if (!slot) return h`<div></div>`;
                const inSel = sel && slot.start >= sel.start && slot.start < sel.end;
                const label = slot.state === 'MINE' ? 'tua' : '';
                return h`<button class="slot slot--${slot.state} ${inSel ? (slot.start === sel.start ? 'sel' : 'sel-range') : ''}" data-d="${c}" data-r="${r}" ${slot.state === 'FREE' ? '' : 'disabled'} title="${t} · ${{ FREE: 'Libero', BUSY: 'Occupato', MINE: 'Tua prenotazione', PAST: 'Passato', OUT_OF_RANGE: 'Non ancora prenotabile' }[slot.state]}">${label}</button>`;
              })}`)}
          </div>
        </div>
        <div class="legend">
          <span><i class="slot--FREE" style="border:1px solid #cbeedd"></i>Libero</span>
          <span><i class="slot--BUSY"></i>Occupato</span>
          <span><i style="background:var(--ink)"></i>Tue prenotazioni</span>
          <span><i style="background:var(--accent)"></i>Selezione</span>
        </div>
      </div>
      <div class="card" id="panel"></div>
    </div>`;

  document.getElementById('prev').addEventListener('click', () => { state.week[id] = addDays(from, -7) < today ? today : addDays(from, -7); renderSpace(id); });
  document.getElementById('next').addEventListener('click', () => { state.week[id] = addDays(from, 7); renderSpace(id); });
  main.querySelectorAll('.slot--FREE').forEach((b) => b.addEventListener('click', () => {
    const day = days[+b.dataset.d];
    const r = +b.dataset.r;
    // Slot liberi consecutivi a partire da quello scelto: limitano le durate proponibili.
    let free = 0;
    while (r + free < day.slots.length && day.slots[r + free].state === 'FREE' && free < s.maxSlots) free++;
    const slots = Math.min(Math.max(s.minSlots, sel?.slots || s.minSlots), free);
    state.selection = { spaceId: s.id, start: day.slots[r].start, slots, free, day: day.date };
    state.selection.end = endOf(state.selection, s);
    renderSpace(id);
  }));
  renderPanel(s);
}
function endOf(sel, s) { return isoLocal(new Date(parse(sel.start).getTime() + sel.slots * s.slotMinutes * 60000)); }

function renderPanel(s) {
  const panel = document.getElementById('panel');
  const sel = state.selection && state.selection.spaceId === s.id ? state.selection : null;
  if (!sel) {
    panel.innerHTML = html`<div class="card__head"><h2>La tua prenotazione</h2></div>
      <div class="card__body summary">
        <p class="muted" style="margin:0">Scegli uno slot libero nel calendario per iniziare.</p>
        <p class="hint" style="margin:0">Durata da ${durationLabel(s.minSlots * s.slotMinutes)} a ${durationLabel(s.maxSlots * s.slotMinutes)}. Si prenota fino a 30 giorni in anticipo e si annulla fino a 2 ore prima.</p>
      </div>`;
    return;
  }
  const tooShort = sel.free < s.minSlots;
  const options = [];
  for (let n = s.minSlots; n <= Math.min(s.maxSlots, sel.free); n++) options.push(n);
  panel.innerHTML = html`
    <div class="card__head"><h2>La tua prenotazione</h2><button class="btn" id="clear" style="padding:4px 10px">Annulla</button></div>
    <form class="card__body summary" id="book-form">
      <dl>
        <dt>Giorno</dt><dd>${fmtDay(parse(sel.start))}</dd>
        <dt>Orario</dt><dd><strong>${hm(sel.start)}–${hm(sel.end)}</strong></dd>
      </dl>
      ${tooShort ? h`<div class="error">Lo slot scelto è troppo corto: servono almeno ${durationLabel(s.minSlots * s.slotMinutes)} consecutivi liberi.</div>` : h`
      <label class="field">Durata
        <select class="input" id="dur">${options.map((n) => h`<option value="${n}" ${n === sel.slots ? 'selected' : ''}>${durationLabel(n * s.slotMinutes)}</option>`)}</select>
      </label>
      <label class="field">Persone<input class="input" name="attendees" type="number" min="1" max="${s.capacity}" value="${Math.min(2, s.capacity)}" required></label>
      <label class="field">Motivo (facoltativo)<input class="input" name="purpose" maxlength="200" placeholder="Es. riunione con il cliente"></label>
      <div class="total"><span class="muted">Importo indicativo</span><strong>${euro(s.hourlyRateCents * sel.slots * s.slotMinutes / 60)}</strong></div>
      <div class="error" id="book-err"></div>
      <button class="btn btn--primary btn--block">${s.requiresApproval ? 'Invia la richiesta' : 'Conferma la prenotazione'}</button>
      <p class="hint" style="margin:0">${s.requiresApproval ? 'La reception valuterà la richiesta: riceverai una email con l\'esito.' : 'Riceverai subito una email di conferma (simulata).'}</p>`}
    </form>`;
  document.getElementById('clear').addEventListener('click', () => { state.selection = null; renderSpace(s.id); });
  if (tooShort) return;
  document.getElementById('dur').addEventListener('change', (e) => { sel.slots = +e.target.value; sel.end = endOf(sel, s); renderSpace(s.id); });
  document.getElementById('book-form').addEventListener('submit', async (e) => {
    e.preventDefault();
    const f = new FormData(e.target);
    const btn = e.target.querySelector('button.btn--primary');
    btn.disabled = true;
    try {
      const b = await api('/bookings', { method: 'POST', body: { spaceId: s.id, start: sel.start, slots: sel.slots, attendees: +f.get('attendees'), purpose: f.get('purpose') || null } });
      state.selection = null;
      await renderSpace(s.id);
      openModal(b.status === 'PENDING' ? 'Richiesta inviata' : 'Prenotazione confermata', h`
        <p style="margin:0">${b.status === 'PENDING' ? 'La reception valuterà la tua richiesta.' : 'Ti aspettiamo!'} Codice <span class="mono">${b.code}</span>.</p>
        <p style="margin:0" class="muted">${s.name} · ${fmtWhen(b)}</p>
        <p class="hint" style="margin:0">Ti abbiamo mandato una email: nella demo la trovi nella sezione "Email ricevute", senza alcun invio reale.</p>`, [
        { label: 'Vedi l\'email', run: async () => { closeModal(); location.hash = '#/emails'; } },
        { label: 'Le mie prenotazioni', cls: 'btn--primary', run: async () => { closeModal(); location.hash = '#/mine'; } },
      ]);
    } catch (x) {
      document.getElementById('book-err').textContent = x.message;
      btn.disabled = false;
      if (/disponibile/.test(x.message)) setTimeout(() => { state.selection = null; renderSpace(s.id); }, 1800);
    }
  });
}

/* ---------- Cliente: le mie prenotazioni ---------- */
async function renderMine() {
  const main = shell('mine', h`<div class="loading">Caricamento…</div>`);
  const list = await api('/bookings/mine');
  const now = todayRome();
  const upcoming = list.filter((b) => parse(b.end) > now && (b.status === 'PENDING' || b.status === 'CONFIRMED')).reverse();
  const other = list.filter((b) => !upcoming.includes(b));
  const table = (rows, empty) => rows.length ? h`
    <table class="list">
      <thead><tr><th>Risorsa</th><th>Quando</th><th class="hide-sm">Codice</th><th>Stato</th></tr></thead>
      <tbody>${rows.map((b) => h`<tr data-id="${b.id}" tabindex="0">
        <td><span style="display:flex;gap:10px;align-items:center">${dot(b.space.color)}<span><span class="t-title">${b.space.name}</span><span class="t-sub">${b.purpose || ''}</span></span></span></td>
        <td>${fmtWhen(b)}</td><td class="hide-sm mono">${b.code}</td><td>${statusPill(b.status)}</td></tr>`)}</tbody>
    </table>` : h`<div class="empty">${empty}</div>`;
  main.innerHTML = html`
    <div class="page-head"><div><h1>Le mie prenotazioni</h1><div class="muted">${upcoming.length} in programma · massimo 5 prenotazioni future per cliente</div></div>
      <a class="btn btn--primary" href="#/book">${icon('plus')} Nuova prenotazione</a></div>
    <div class="card" style="margin-bottom:20px"><div class="card__head"><h2>In programma</h2></div>${table(upcoming, 'Nessuna prenotazione in programma.')}</div>
    <div class="card"><div class="card__head"><h2>Passate e annullate</h2></div>${table(other, 'Ancora niente qui.')}</div>`;
  bindRows(main, renderMine);
}
function bindRows(root, refresh) {
  root.querySelectorAll('tr[data-id]').forEach((tr) => {
    const open = () => bookingModal(tr.dataset.id, refresh).catch((x) => toast(x.message, true));
    tr.addEventListener('click', open);
    tr.addEventListener('keydown', (e) => { if (e.key === 'Enter') open(); });
  });
}

/* ---------- Email simulate ---------- */
async function renderEmails(selected) {
  const main = shell('emails', h`<div class="loading">Caricamento…</div>`);
  const list = await api('/emails');
  const current = list.find((m) => m.id === +selected) || list[0];
  main.innerHTML = html`
    <div class="page-head"><div><h1>${isAdmin() ? 'Email inviate' : 'Email ricevute'}</h1><div class="muted">${list.length} messaggi</div></div></div>
    <div class="banner">Email simulate: nella demo i messaggi non escono dal server, vengono solo mostrati qui. In produzione partirebbero via SMTP o da un servizio transazionale.</div>
    <div class="card mailbox">
      <div class="mail-list">
        ${list.length ? list.map((m) => h`<button class="mail-item ${current && m.id === current.id ? 'active' : ''}" data-id="${m.id}"><strong>${m.subject}</strong><small>${isAdmin() ? m.to + ' · ' : ''}${fmtStamp(m.sentAt)}</small></button>`) : h`<div class="empty">Nessuna email.</div>`}
      </div>
      <div class="mail-view">
        ${current ? h`<h2>${current.subject}</h2>
          <div class="muted" style="font-size:13px">Da: Hub Partenope &lt;noreply@demo.invalid&gt; · A: ${current.to} · ${fmtStamp(current.sentAt)}</div>
          <pre>${current.body}</pre>` : ''}
      </div>
    </div>`;
  main.querySelectorAll('.mail-item').forEach((b) => b.addEventListener('click', () => renderEmails(b.dataset.id)));
}

/* ---------- Reception: calendario del giorno ---------- */
const CAL_FROM = 8, CAL_TO = 23; // 15 ore visibili
async function renderCalendar() {
  const main = shell('calendar', h`<div class="loading">Caricamento…</div>`);
  const now = todayRome();
  const date = state.calDate || startOfDay(now);
  const [list, all] = await Promise.all([api('/calendar?date=' + isoDate(date)), spaces(true)]);
  const pct = (iso) => { const d = parse(iso); return Math.max(0, Math.min(100, ((d.getHours() + d.getMinutes() / 60 - CAL_FROM) / (CAL_TO - CAL_FROM)) * 100)); };
  const tpct = (t) => { const [hh, mm] = t.split(':').map(Number); return Math.max(0, Math.min(100, ((hh + mm / 60 - CAL_FROM) / (CAL_TO - CAL_FROM)) * 100)); };
  const dayName = DAYS[(date.getDay() + 6) % 7];
  const isToday = isoDate(date) === isoDate(now);
  const nowPct = ((now.getHours() + now.getMinutes() / 60 - CAL_FROM) / (CAL_TO - CAL_FROM)) * 100;
  const confirmed = list.filter((b) => b.status === 'CONFIRMED').length;
  main.innerHTML = html`
    <div class="page-head">
      <div><h1>Calendario</h1><div class="muted">${cap(fmtDay(date))} · ${confirmed} confermate, ${list.length - confirmed} in attesa</div></div>
      <div class="weeknav">
        <button class="btn" id="prev" aria-label="Giorno precedente">←</button>
        <button class="btn" id="today">Oggi</button>
        <input class="input" type="date" id="pick" value="${isoDate(date)}" style="width:auto">
        <button class="btn" id="next" aria-label="Giorno successivo">→</button>
      </div>
    </div>
    <div class="card"><div class="grid-wrap"><div class="timeline-cal">
      <div class="tl-hours"><div></div><div>${Array.from({ length: CAL_TO - CAL_FROM }, (_, i) => h`<span>${pad(CAL_FROM + i)}</span>`)}</div></div>
      ${all.filter((s) => s.active).map((s) => {
        const open = s.openDays.includes(dayName);
        const rows = list.filter((b) => b.space.id === s.id);
        return h`<div class="tl-row">
          <div class="tl-name">${dot(s.color)}<span>${s.name}<small>${s.openTime.slice(0, 5)}–${s.closeTime.slice(0, 5)}</small></span></div>
          <div class="tl-track">
            ${open ? h`<div class="tl-closed" style="left:0;width:${tpct(s.openTime)}%"></div><div class="tl-closed" style="left:${tpct(s.closeTime)}%;right:0"></div>` : h`<div class="tl-closed" style="left:0;right:0"></div>`}
            ${rows.map((b) => h`<button class="tl-block tl-block--${b.status}" data-id="${b.id}" style="left:${pct(b.start)}%;width:calc(${pct(b.end) - pct(b.start)}% - 3px);background:${s.color}" title="${b.customer.fullName} · ${hm(b.start)}–${hm(b.end)}${b.status === 'PENDING' ? ' · in attesa' : ''}">${b.customer.fullName}<small>${hm(b.start)}–${hm(b.end)}</small></button>`)}
            ${isToday && nowPct > 0 && nowPct < 100 ? h`<div class="tl-now" style="left:${nowPct}%"></div>` : ''}
          </div></div>`;
      })}
    </div></div></div>
    <div class="legend" style="padding:12px 0 0"><span><i style="background:#3d7fe0"></i>Confermata (colore della risorsa)</span><span><i style="background:repeating-linear-gradient(45deg,#e3a019,#e3a019 3px,#eab23f 3px,#eab23f 6px)"></i>In attesa di approvazione</span><span><i style="background:var(--danger);width:3px"></i>Adesso</span></div>`;
  const go = (d) => { state.calDate = d; renderCalendar(); };
  document.getElementById('prev').addEventListener('click', () => go(addDays(date, -1)));
  document.getElementById('next').addEventListener('click', () => go(addDays(date, 1)));
  document.getElementById('today').addEventListener('click', () => go(startOfDay(now)));
  document.getElementById('pick').addEventListener('change', (e) => e.target.value && go(parse(e.target.value)));
  main.querySelectorAll('.tl-block').forEach((b) => b.addEventListener('click', () => bookingModal(b.dataset.id, renderCalendar).catch((x) => toast(x.message, true))));
}

/* ---------- Reception: da approvare ---------- */
async function renderPending() {
  const main = shell('pending', h`<div class="loading">Caricamento…</div>`);
  const list = await api('/bookings/pending');
  main.innerHTML = html`
    <div class="page-head"><div><h1>Da approvare</h1><div class="muted">Richieste per le risorse con approvazione obbligatoria</div></div></div>
    <div class="card">${list.length ? h`
      <table class="list">
        <thead><tr><th>Cliente</th><th>Risorsa</th><th>Quando</th><th class="num hide-sm">Persone</th><th class="hide-sm">Ricevuta</th></tr></thead>
        <tbody>${list.map((b) => h`<tr data-id="${b.id}" tabindex="0">
          <td><span style="display:flex;gap:10px;align-items:center">${avatar(b.customer.id, b.customer.fullName)}<span><span class="t-title">${b.customer.fullName}</span><span class="t-sub">${b.purpose || ''}</span></span></span></td>
          <td>${dot(b.space.color)} ${b.space.name}</td><td>${fmtWhen(b)}</td><td class="num hide-sm">${b.attendees}</td><td class="hide-sm muted">${fmtStamp(b.createdAt)}</td></tr>`)}</tbody>
      </table>` : h`<div class="empty">Nessuna richiesta in attesa. 🎉</div>`}</div>`;
  bindRows(main, renderPending);
}

/* ---------- Reception: elenco con filtri ---------- */
async function renderBookings() {
  const main = shell('bookings', h`<div class="loading">Caricamento…</div>`);
  const all = await spaces();
  const f = state.listFilter;
  const today = startOfDay(todayRome());
  f.from = f.from || isoDate(addDays(today, -7));
  f.to = f.to || isoDate(addDays(today, 14));
  main.innerHTML = html`
    <div class="page-head"><div><h1>Prenotazioni</h1><div class="muted" id="count">&nbsp;</div></div></div>
    <form class="toolbar" id="filters">
      <label class="field" style="font-weight:400">Dal<input class="input" type="date" name="from" value="${f.from}"></label>
      <label class="field" style="font-weight:400">Al<input class="input" type="date" name="to" value="${f.to}"></label>
      <label class="field" style="font-weight:400">Risorsa<select class="input" name="spaceId"><option value="">Tutte</option>${all.map((s) => h`<option value="${s.id}" ${String(s.id) === f.spaceId ? 'selected' : ''}>${s.name}</option>`)}</select></label>
      <label class="field" style="font-weight:400">Stato<select class="input" name="status"><option value="">Tutti</option>${Object.entries(STATUS).map(([k, l]) => h`<option value="${k}" ${k === f.status ? 'selected' : ''}>${l}</option>`)}</select></label>
    </form>
    <div class="card" id="results"><div class="loading">Caricamento…</div></div>`;
  const load = async () => {
    const q = new URLSearchParams({ from: f.from, to: f.to });
    if (f.spaceId) q.set('spaceId', f.spaceId);
    if (f.status) q.set('status', f.status);
    const res = document.getElementById('results');
    try {
      const list = await api('/bookings?' + q);
      document.getElementById('count').textContent = `${list.length} prenotazioni`;
      res.innerHTML = list.length ? html`<table class="list">
        <thead><tr><th>Quando</th><th>Risorsa</th><th>Cliente</th><th class="hide-sm">Codice</th><th class="num hide-sm">Importo</th><th>Stato</th></tr></thead>
        <tbody>${list.map((b) => h`<tr data-id="${b.id}" tabindex="0"><td>${fmtShort(parse(b.start))} · ${hm(b.start)}–${hm(b.end)}</td><td>${dot(b.space.color)} ${b.space.name}</td><td>${b.customer.fullName}</td><td class="hide-sm mono">${b.code}</td><td class="num hide-sm">${euro(b.amountCents)}</td><td>${statusPill(b.status)}</td></tr>`)}</tbody></table>`
        : html`<div class="empty">Nessuna prenotazione con questi filtri.</div>`;
      bindRows(res, load);
    } catch (x) { res.innerHTML = html`<div class="empty">${x.message}</div>`; }
  };
  document.getElementById('filters').addEventListener('change', (e) => { f[e.target.name] = e.target.value; load(); });
  load();
}

/* ---------- Dashboard ---------- */
function dayChart(days) {
  const W = 640, H = 180, P = 24, max = Math.max(4, ...days.map((d) => d.confirmed + d.cancelled));
  const bw = (W - P * 2) / days.length;
  const y = (v) => H - P - (v / max) * (H - P * 2);
  const bars = days.map((d, i) => {
    const x = P + i * bw + 4, w = bw - 8;
    const dd = parse(d.date);
    return `<rect x="${x}" y="${y(d.confirmed)}" width="${w}" height="${H - P - y(d.confirmed)}" rx="3" fill="#13a36d"><title>${d.confirmed} confermate</title></rect>`
      + `<rect x="${x}" y="${y(d.confirmed + d.cancelled)}" width="${w}" height="${y(d.confirmed) - y(d.confirmed + d.cancelled)}" rx="3" fill="#d6455d" opacity=".75"><title>${d.cancelled} annullate</title></rect>`
      + `<text x="${x + w / 2}" y="${H - 6}" text-anchor="middle" font-size="10" fill="#677089">${dd.getDate()}</text>`;
  }).join('');
  return `<svg viewBox="0 0 ${W} ${H}" role="img" aria-label="Prenotazioni degli ultimi 14 giorni">${bars}</svg>`;
}
async function renderDashboard() {
  const main = shell('dashboard', h`<div class="loading">Caricamento…</div>`);
  const d = await api('/dashboard');
  const maxHour = Math.max(1, ...d.byHour);
  const hours = d.byHour.map((v, i) => [i, v]).slice(7, 24);
  main.innerHTML = html`
    <div class="page-head"><div><h1>Dashboard</h1><div class="muted">Andamento di Hub Partenope</div></div></div>
    <div class="kpis">
      <div class="card kpi"><span>Prenotazioni oggi</span><strong>${d.today}</strong><small>confermate</small></div>
      <div class="card kpi ${d.pending ? 'kpi--alert' : ''}"><span>Da approvare</span><strong>${d.pending}</strong><small>richieste in attesa</small></div>
      <div class="card kpi"><span>Occupazione</span><strong>${d.occupancyNext7}%</strong><small>prossimi 7 giorni</small></div>
      <div class="card kpi"><span>Disdette</span><strong>${d.cancelRate30}%</strong><small>ultimi 30 giorni</small></div>
      <div class="card kpi"><span>Incasso previsto</span><strong>${(d.revenueNext7Cents / 100).toLocaleString('it-IT', { style: 'currency', currency: 'EUR', maximumFractionDigits: 0 })}</strong><small>prossimi 7 giorni</small></div>
    </div>
    <div class="dash">
      <div class="card chart"><div class="card__head"><h2>Prenotazioni degli ultimi 14 giorni</h2></div><div class="card__body">
        <div class="legend"><span><i style="background:#13a36d"></i>Confermate</span><span><i style="background:#d6455d;opacity:.75"></i>Annullate</span></div>
        ${raw(dayChart(d.last14Days))}</div></div>
      <div class="card"><div class="card__head"><h2>Occupazione per risorsa · 7 giorni</h2></div><div class="card__body bars">
        ${d.occupancy.map((o) => h`<div class="bar"><span>${o.name}</span><div class="bar__track"><div class="bar__fill" style="width:${o.percent}%;background:${o.color}"></div></div><b>${o.percent}%</b></div>`)}
      </div></div>
      <div class="card wide"><div class="card__head"><h2>Fasce orarie più richieste · ultimi 30 giorni</h2></div><div class="card__body">
        <div class="hbars" style="grid-template-columns:repeat(${hours.length},1fr)">${hours.map(([i, v]) => h`<div style="height:${(v / maxHour) * 100}%" title="${pad(i)}:00 · ${v} mezz'ore prenotate"></div>`)}</div>
        <div class="hbars-axis" style="grid-template-columns:repeat(${hours.length},1fr)">${hours.map(([i]) => h`<span>${pad(i)}</span>`)}</div>
      </div></div>
    </div>`;
}

/* ---------- Admin: risorse ---------- */
async function renderSpaces() {
  const main = shell('spaces', h`<div class="loading">Caricamento…</div>`);
  const list = await spaces(true);
  main.innerHTML = html`
    <div class="page-head"><div><h1>Risorse</h1><div class="muted">Orari, durata massima, approvazione e tariffe. Le modifiche valgono per le nuove prenotazioni.</div></div></div>
    <div class="card grid-wrap"><table class="simple edit-table" style="min-width:920px">
      <thead><tr><th>Risorsa</th><th>Apertura</th><th>Giorni</th><th>Durata max</th><th>€/ora</th><th>Approvazione</th><th>Attiva</th><th></th></tr></thead>
      <tbody>${list.map((s) => h`<tr data-id="${s.id}">
        <td><span style="display:flex;gap:8px;align-items:center">${dot(s.color)}<span><strong>${s.name}</strong><br><small class="muted">slot ${s.slotMinutes} min · ${s.capacity} posti</small></span></span></td>
        <td style="white-space:nowrap"><input class="input" type="time" name="openTime" value="${s.openTime.slice(0, 5)}" step="1800" style="width:96px"> – <input class="input" type="time" name="closeTime" value="${s.closeTime.slice(0, 5)}" step="1800" style="width:96px"></td>
        <td><div class="days">${DAYS.map((d, i) => h`<label title="${d}"><input type="checkbox" name="day" value="${d}" ${s.openDays.includes(d) ? 'checked' : ''}><span>${DAY_SHORT[i]}</span></label>`)}</div></td>
        <td><select class="input" name="maxSlots">${Array.from({ length: 8 }, (_, i) => i + 1).filter((n) => n >= s.minSlots).map((n) => h`<option value="${n}" ${n === s.maxSlots ? 'selected' : ''}>${durationLabel(n * s.slotMinutes)}</option>`)}</select></td>
        <td><input class="input num" type="number" name="rate" min="0" max="1000" step="1" value="${s.hourlyRateCents / 100}" style="width:72px"></td>
        <td><label class="switch"><input type="checkbox" name="requiresApproval" ${s.requiresApproval ? 'checked' : ''}> sì</label></td>
        <td><label class="switch"><input type="checkbox" name="active" ${s.active ? 'checked' : ''}> sì</label></td>
        <td><button class="btn" data-save>Salva</button></td></tr>`)}</tbody>
    </table></div>`;
  main.querySelectorAll('[data-save]').forEach((btn) => btn.addEventListener('click', async () => {
    const tr = btn.closest('tr');
    const val = (n) => tr.querySelector(`[name=${n}]`);
    const body = {
      openTime: val('openTime').value, closeTime: val('closeTime').value,
      openDays: [...tr.querySelectorAll('[name=day]:checked')].map((x) => x.value),
      maxSlots: +val('maxSlots').value, hourlyRateCents: Math.round(+val('rate').value * 100),
      requiresApproval: val('requiresApproval').checked, active: val('active').checked,
    };
    btn.disabled = true;
    try { await api('/admin/spaces/' + tr.dataset.id, { method: 'PATCH', body }); state.spaces = null; toast('Risorsa aggiornata'); }
    catch (x) { toast(x.message, true); }
    btn.disabled = false;
  }));
}

/* ---------- Admin: utenti ---------- */
async function renderUsers() {
  const main = shell('users', h`<div class="loading">Caricamento…</div>`);
  const list = await api('/admin/users');
  main.innerHTML = html`
    <div class="page-head"><div><h1>Utenti</h1><div class="muted">Gli utenti demo sono protetti: non si possono disattivare né cambiare di ruolo.</div></div></div>
    <div class="card"><table class="simple">
      <thead><tr><th>Nome</th><th class="hide-sm">Email</th><th>Ruolo</th><th>Attivo</th></tr></thead>
      <tbody>${list.map((u) => h`<tr data-id="${u.id}">
        <td><span style="display:flex;gap:10px;align-items:center">${avatar(u.id, u.fullName)}<span><strong>${u.fullName}</strong>${u.demo ? h` <span class="badge badge--accent">demo</span>` : ''}<br><small class="muted">${u.company || ''}</small></span></span></td>
        <td class="hide-sm">${u.email}</td>
        <td><select class="input" name="role" style="width:auto" ${u.demo ? 'disabled' : ''}>${Object.entries(ROLE).map(([k, l]) => h`<option value="${k}" ${k === u.role ? 'selected' : ''}>${l}</option>`)}</select></td>
        <td><label class="switch"><input type="checkbox" name="active" ${u.active ? 'checked' : ''} ${u.demo ? 'disabled' : ''}> ${u.active ? 'sì' : 'no'}</label></td></tr>`)}</tbody>
    </table></div>`;
  main.querySelectorAll('tr[data-id] select, tr[data-id] input').forEach((el) => el.addEventListener('change', async () => {
    const tr = el.closest('tr');
    const body = el.name === 'role' ? { role: el.value } : { active: el.checked };
    try { await api('/admin/users/' + tr.dataset.id, { method: 'PATCH', body }); toast('Utente aggiornato'); }
    catch (x) { toast(x.message, true); }
    renderUsers();
  }));
}

/* ---------- Router ---------- */
let routeSeq = 0;
async function route() {
  const seq = ++routeSeq;
  closeModal();
  if (!state.token) return renderLogin();
  const [, page, id] = (location.hash || '').split('/');
  const staff = isStaff();
  try {
    if (staff && page === 'pending') return await renderPending();
    if (staff && page === 'bookings') return await renderBookings();
    if (staff && page === 'dashboard') return await renderDashboard();
    if (isAdmin() && page === 'spaces') return await renderSpaces();
    if (isAdmin() && page === 'users') return await renderUsers();
    if (page === 'emails' && (!staff || isAdmin())) return await renderEmails();
    if (staff) return await renderCalendar();
    if (page === 'book' && id) return await renderSpace(id);
    if (page === 'mine') return await renderMine();
    return await renderBook();
  } catch (x) {
    // Una navigazione più recente ha già sostituito la pagina: l'errore di quella vecchia non interessa.
    if (seq !== routeSeq) return;
    console.error(x);
    if (state.token) toast(x.message, true);
  }
}
window.addEventListener('hashchange', route);
route();
