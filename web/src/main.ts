import './styles.css';
import type { Orb, OrbMode } from './orb';

const reduced = window.matchMedia('(prefers-reduced-motion: reduce)').matches;
const $ = <T extends Element = HTMLElement>(s: string, r: ParentNode = document) => r.querySelector(s) as T | null;
const $$ = <T extends Element = HTMLElement>(s: string, r: ParentNode = document) => Array.from(r.querySelectorAll(s)) as T[];

/* ------------------------------------------------------------------ */
/* Platform detection                                                  */
/* ------------------------------------------------------------------ */
type OS = 'windows' | 'mac' | 'linux' | 'android' | 'ios' | 'other';
const REL = 'https://github.com/titan717/helium/releases/latest/download/';

function detectOS(): OS {
  const ua = navigator.userAgent;
  const p = ((navigator as any).userAgentData?.platform || navigator.platform || '').toLowerCase();
  if (/android/i.test(ua)) return 'android';
  if (/iphone|ipad|ipod/i.test(ua) || (p === 'macintel' && navigator.maxTouchPoints > 1)) return 'ios';
  if (p.includes('win') || /windows/i.test(ua)) return 'windows';
  if (p.includes('mac') || /mac os/i.test(ua)) return 'mac';
  if (p.includes('linux') || /linux|x11|cros/i.test(ua)) return 'linux';
  return 'other';
}

const os = detectOS();
document.documentElement.dataset.os = os;

function setupDownload() {
  const btn = $<HTMLAnchorElement>('#hero-download');
  const label = $('[data-dl-label]');
  const meta = $('[data-dl-meta]');
  if (!btn || !label || !meta) return;
  const all = '<a href="#download">All platforms</a>';
  const map: Record<OS, { label: string; href: string; meta: string } | null> = {
    windows: { label: 'Download for Windows', href: REL + 'Helium-windows-x64-setup.exe', meta: `Free. Windows 10 and 11. Prefer an <a href="${REL}Helium-windows-x64.msi">.msi</a>?` },
    mac: { label: 'Download for Mac', href: REL + 'Helium-macos-arm64.dmg', meta: `Free. For Apple silicon. On an Intel Mac? <a href="${REL}Helium-macos-x64.dmg">Get this one</a>.` },
    linux: { label: 'Download for Linux', href: REL + 'Helium-linux-amd64.deb', meta: `Free. Debian and Ubuntu. Also <a href="${REL}Helium-linux-x86_64.rpm">.rpm</a> and <a href="${REL}Helium-linux-x86_64.tar.gz">.tar.gz</a>.` },
    android: { label: 'Download for Android', href: REL + 'Helium-android.apk', meta: `Free. Android 8 and later. ${all}.` },
    ios: null,
    other: null,
  };
  const m = map[os];
  if (m) {
    label.textContent = m.label;
    btn.href = m.href;
    meta.innerHTML = m.meta;
    meta.querySelectorAll('a').forEach((a) => a.classList.add('inline-link'));
    const card = $(`.dl[data-os="${os}"]`);
    card?.classList.add('mine');
    // Intel Mac detection where the browser exposes it (Chromium only)
    if (os === 'mac') {
      (navigator as any).userAgentData?.getHighEntropyValues?.(['architecture']).then((v: any) => {
        if (v?.architecture === 'x86') {
          btn.href = REL + 'Helium-macos-x64.dmg';
          meta.innerHTML = `Free. For Intel Macs. On Apple silicon? <a class="inline-link" href="${REL}Helium-macos-arm64.dmg">Get this one</a>.`;
        }
      }).catch(() => {});
    }
  } else if (os === 'ios') {
    label.textContent = 'Get it for your computer';
    meta.textContent = "Helium isn't on iPhone or iPad. It runs on Windows, macOS, Linux and Android.";
  }
  // keycaps per OS
  const isMac = os === 'mac' || os === 'ios';
  const k1 = isMac ? 'Control' : 'Ctrl';
  const k2 = isMac ? 'Option' : 'Win';
  const k3 = isMac ? 'Command' : 'Alt';
  $$('[data-os-k1],[data-k1]').forEach((k) => (k.textContent = k1));
  $$('[data-os-k2],[data-k2]').forEach((k) => (k.textContent = k2));
  $$('[data-os-k3]').forEach((k) => (k.textContent = k3));
}

/* ------------------------------------------------------------------ */
/* Nav                                                                  */
/* ------------------------------------------------------------------ */
function setupNav() {
  const nav = $('.nav');
  const onScroll = () => nav?.classList.toggle('scrolled', window.scrollY > 8);
  window.addEventListener('scroll', onScroll, { passive: true });
  onScroll();
  const btn = $<HTMLButtonElement>('.nav-menu');
  const menu = $('#mobile-menu');
  if (!btn || !menu) return;
  const set = (open: boolean) => {
    btn.setAttribute('aria-expanded', String(open));
    btn.setAttribute('aria-label', open ? 'Close menu' : 'Open menu');
    menu.hidden = !open;
  };
  btn.addEventListener('click', () => set(btn.getAttribute('aria-expanded') !== 'true'));
  menu.addEventListener('click', (e) => { if ((e.target as HTMLElement).tagName === 'A') set(false); });
  document.addEventListener('keydown', (e) => { if (e.key === 'Escape') set(false); });
}

/* ------------------------------------------------------------------ */
/* Reveal                                                               */
/* ------------------------------------------------------------------ */
function setupReveal() {
  const els = $$('.reveal');
  if (reduced || !('IntersectionObserver' in window)) { els.forEach((e) => e.classList.add('in')); return; }
  // stagger siblings
  const groups = new Map<Element, number>();
  els.forEach((el) => {
    const parent = el.parentElement!;
    const n = groups.get(parent) ?? 0;
    groups.set(parent, n + 1);
    el.style.setProperty('--d', `${Math.min(n, 5) * 70}ms`);
  });
  const io = new IntersectionObserver((entries) => {
    entries.forEach((en) => { if (en.isIntersecting) { en.target.classList.add('in'); io.unobserve(en.target); } });
  }, { rootMargin: '0px 0px -8% 0px', threshold: 0.08 });
  els.forEach((el) => io.observe(el));
}

/* ------------------------------------------------------------------ */
/* Hero orb (Three.js, lazy)                                            */
/* ------------------------------------------------------------------ */
let orb: Orb | null = null;
const orbQueue: OrbMode[] = [];
function orbMode(m: OrbMode) { if (orb) orb.setMode(m); else orbQueue.splice(0, orbQueue.length, m); }
function orbPulse(s = 1) { orb?.pulse(s); }

function webglOK() {
  try {
    const c = document.createElement('canvas');
    return !!(c.getContext('webgl2') || c.getContext('webgl'));
  } catch { return false; }
}

async function setupOrb() {
  const host = $('#orb');
  if (!host) return;
  if (!webglOK()) { host.classList.add('gl-failed'); return; }
  try {
    const { createOrb } = await import('./orb');
    orb = createOrb(host, { reducedMotion: reduced });
    if (!orb) { host.classList.add('gl-failed'); return; }
    requestAnimationFrame(() => host.classList.add('gl-ready'));
    if (orbQueue.length) orb.setMode(orbQueue[0]);
  } catch (err) {
    console.warn('Orb unavailable', err);
    host.classList.add('gl-failed');
  }
}

/* ------------------------------------------------------------------ */
/* Hero demo                                                            */
/* ------------------------------------------------------------------ */
interface Scene {
  avatar: string; to: string; ctx: string; ph: string; mail?: boolean;
  thread: string; words: string[]; cut: number[]; clean: string;
}
const SCENES: Scene[] = [
  {
    avatar: 'RK', to: 'Ravi Kumar', ctx: 'Online', ph: 'Message',
    thread: '<p class="bubble in">are we still on for today?</p>',
    words: ['um', 'so', 'can', 'we,', 'uh,', 'meet', 'at', '5,', 'actually', '6'],
    cut: [0, 1, 4, 7, 8],
    clean: 'Can we meet at 6?',
  },
  {
    avatar: 'PS', to: 'Priya Shah', ctx: 'Re: Launch deck', ph: 'Write your reply', mail: true,
    thread: '<p class="mail-line"><b>To</b> priya@northwind.studio</p>',
    words: ['hi', 'priya', 'so', 'the', 'deck', 'is', 'uh', 'done,', "I'll", 'send', 'it', 'tonight', 'and', 'um', 'we', 'still', 'need', 'the', 'budget', 'the', 'timeline', 'and', 'the', 'hiring', 'plan'],
    cut: [2, 6, 13],
    clean: "Hi Priya,\n\nThe deck is done, and I'll send it tonight. We still need:\n\n1. The budget\n2. The timeline\n3. The hiring plan",
  },
  {
    avatar: 'MA', to: 'Maa', ctx: 'Hinglish works too', ph: 'Message',
    thread: '<p class="bubble in">dinner pe aa rahe ho?</p>',
    words: ['haan', 'um', 'main', '8', 'baje', 'tak', 'reach', 'kar', 'jaunga,', 'nahi', 'nahi,', '8:30', 'tak'],
    cut: [1, 3, 4, 9, 10],
    clean: 'Haan, main 8:30 tak reach kar jaunga.',
  },
];

function setupDemo() {
  const stage = $('#stage');
  if (!stage) return;
  const tabs = $$<HTMLButtonElement>('.app-tab');
  const pauseBtn = $<HTMLButtonElement>('[data-pause]')!;
  const status = $('#demo-status')!;
  const heard = $('#demo-heard')!;
  const text = $('#demo-text')!;
  const field = $('#demo-field')!;
  const ph = $('#demo-ph')!;
  const avatar = $('#demo-avatar')!;
  const to = $('#demo-to')!;
  const ctx = $('#demo-ctx')!;
  const thread = $('#demo-thread')!;
  const keys = $$('[data-keys] kbd');
  const card = $('.app-card')!;

  let idx = 0;
  let token = 0;
  let paused = reduced;
  if (reduced) { pauseBtn.setAttribute('aria-pressed', 'true'); pauseBtn.setAttribute('aria-label', 'Play demo'); }

  const sleep = (ms: number, my: number) => new Promise<void>((res, rej) => setTimeout(() => (my === token ? res() : rej(new Error('cancel'))), ms));

  function setStatus(s: string, cls = '') {
    status.textContent = s;
    status.className = 'heard-label' + (cls ? ' ' + cls : '');
  }
  function setKeys(down: boolean) { keys.forEach((k) => k.classList.toggle('down', down)); }

  function loadScene(i: number) {
    const s = SCENES[i];
    tabs.forEach((t, j) => t.setAttribute('aria-selected', String(j === i)));
    avatar.textContent = s.avatar;
    to.textContent = s.to;
    ctx.textContent = s.ctx;
    thread.innerHTML = s.thread;
    ph.textContent = s.ph;
    field.classList.toggle('mail', !!s.mail);
    card.classList.toggle('is-mail', !!s.mail);
    text.textContent = '';
    heard.classList.remove('fade');
    heard.innerHTML = s.words.map((w, j) => `<span class="w${s.cut.includes(j) ? ' filler' : ''}">${w}</span>`).join(' ');
  }

  function showFinal(i: number) {
    loadScene(i);
    $$('.w', heard).forEach((w) => { w.classList.add('on'); if (w.classList.contains('filler')) w.classList.add('cut'); });
    text.textContent = SCENES[i].clean;
    setStatus('Typed', 'done');
    setKeys(false);
    orbMode('idle');
  }

  async function run(i: number) {
    const my = ++token;
    try {
      loadScene(i);
      setStatus('Hold to talk');
      orbMode('idle');
      field.classList.add('focus');
      await sleep(900, my);
      setKeys(true);
      setStatus('Listening', 'live');
      orbMode('listen');
      await sleep(260, my);
      const ws = $$('.w', heard);
      for (const w of ws) {
        w.classList.add('on');
        orbPulse(w.classList.contains('filler') ? 0.4 : 0.8);
        await sleep(110 + w.textContent!.length * 34, my);
      }
      await sleep(300, my);
      setKeys(false);
      setStatus('Cleaning up', 'live');
      orbMode('think');
      for (const w of ws.filter((w) => w.classList.contains('filler'))) {
        w.classList.add('cut');
        await sleep(90, my);
      }
      await sleep(650, my);
      heard.classList.add('fade');
      text.innerHTML = '';
      const span = document.createElement('span');
      span.className = 'ins';
      span.textContent = SCENES[i].clean;
      text.appendChild(span);
      orbMode('done');
      setStatus('Typed', 'done');
      await sleep(3200, my);
      field.classList.remove('focus');
      if (!paused) { idx = (i + 1) % SCENES.length; run(idx); }
    } catch { /* cancelled */ }
  }

  tabs.forEach((t, j) => t.addEventListener('click', () => {
    idx = j;
    if (paused) { token++; showFinal(j); } else run(j);
  }));
  // arrow keys between tabs
  tabs.forEach((t, j) => t.addEventListener('keydown', (e) => {
    if (e.key !== 'ArrowRight' && e.key !== 'ArrowLeft') return;
    const n = (j + (e.key === 'ArrowRight' ? 1 : -1) + tabs.length) % tabs.length;
    tabs[n].focus(); tabs[n].click();
  }));
  pauseBtn.addEventListener('click', () => {
    paused = !paused;
    pauseBtn.setAttribute('aria-pressed', String(paused));
    pauseBtn.setAttribute('aria-label', paused ? 'Play demo' : 'Pause demo');
    if (paused) { token++; showFinal(idx); } else run(idx);
  });

  // gentle 3D tilt of the app card toward the pointer
  if (!reduced && window.matchMedia('(pointer: fine)').matches) {
    stage.addEventListener('pointermove', (e) => {
      const r = stage.getBoundingClientRect();
      const x = (e.clientX - r.left) / r.width - 0.5;
      const y = (e.clientY - r.top) / r.height - 0.5;
      card.style.setProperty('--ty', `${x * 6}deg`);
      card.style.setProperty('--tx', `${-y * 5}deg`);
    });
    stage.addEventListener('pointerleave', () => { card.style.setProperty('--ty', '0deg'); card.style.setProperty('--tx', '0deg'); });
  }

  // run only while visible
  let started = false;
  const io = new IntersectionObserver((en) => {
    const vis = en[0].isIntersecting;
    if (vis && !started) { started = true; if (paused) showFinal(idx); else run(idx); }
    else if (!vis && started && !paused) { token++; started = false; }
  }, { threshold: 0.25 });
  io.observe(stage);
  showFinal(0);
}

/* ------------------------------------------------------------------ */
/* Orbit of apps                                                        */
/* ------------------------------------------------------------------ */
const ICONS: [string, string][] = [
  ['Email', '<path d="M4 6h16v12H4z"/><path d="m4 7 8 6 8-6"/>'],
  ['Chat', '<path d="M5 5h14v10H9l-4 4z"/>'],
  ['Docs', '<path d="M7 3h7l4 4v14H7z"/><path d="M14 3v4h4M10 12h5M10 16h5"/>'],
  ['Code', '<path d="m9 8-4 4 4 4M15 8l4 4-4 4"/>'],
  ['Terminal', '<path d="M4 5h16v14H4z"/><path d="m8 10 2.5 2L8 14M13 15h3"/>'],
  ['Browser', '<circle cx="12" cy="12" r="8"/><path d="M4 12h16M12 4c2.5 2.5 2.5 13.5 0 16M12 4c-2.5 2.5-2.5 13.5 0 16"/>'],
  ['Notes', '<path d="M6 4h12v16H6z"/><path d="M9 9h6M9 13h6M9 17h3"/>'],
  ['AI chat', '<path d="M12 4v3M12 17v3M4 12h3M17 12h3"/><circle cx="12" cy="12" r="4"/>'],
  ['Search', '<circle cx="11" cy="11" r="6"/><path d="m16 16 4 4"/>'],
];

function setupOrbit() {
  const wrap = $('#orbit');
  const ring = $('#orbit-ring');
  if (!wrap || !ring) return;
  const floor = document.createElement('div');
  floor.className = 'orbit-floor';
  wrap.prepend(floor);
  const tiles = ICONS.map(([name, path]) => {
    const el = document.createElement('div');
    el.className = 'orbit-tile';
    el.innerHTML = `<span class="t-icon"><svg viewBox="0 0 24 24">${path}</svg></span><span class="t-name">${name}</span>`;
    ring.appendChild(el);
    return el;
  });
  let rot = 0;
  let tiltT = 0.5, tilt = 0.5, yawT = 0, yaw = 0;
  let R = 240, k = 1;
  const measure = () => { k = Math.max(0.62, Math.min(1, wrap.clientWidth / 560)); R = Math.min((wrap.clientWidth / 2 - 50 * k) / 1.18, 250); };
  measure();
  new ResizeObserver(measure).observe(wrap);

  const place = () => {
    const n = tiles.length;
    const f = 1500;
    tiles.forEach((el, i) => {
      const th = rot + yaw + (i / n) * Math.PI * 2;
      const x = Math.sin(th) * R;
      const zc = Math.cos(th) * R;
      const y = zc * Math.sin(tilt);
      const z = zc * Math.cos(tilt);
      const s = f / (f - z);
      const depth = (Math.cos(th) + 1) / 2;
      el.style.transform = `translate3d(${(x * s).toFixed(1)}px, ${(y * s).toFixed(1)}px, 0) scale(${(s * 0.92 * k).toFixed(3)})`;
      el.style.opacity = (0.65 + depth * 0.35).toFixed(2);
      el.classList.toggle('back', depth < 0.55);
      el.style.zIndex = String(depth > 0.5 ? 20 + Math.round(depth * 10) : Math.round(depth * 9));
    });
  };
  place();
  if (reduced) return;
  wrap.addEventListener('pointermove', (e) => {
    const r = wrap.getBoundingClientRect();
    yawT = ((e.clientX - r.left) / r.width - 0.5) * 0.6;
    tiltT = 0.5 + ((e.clientY - r.top) / r.height - 0.5) * 0.3;
  });
  wrap.addEventListener('pointerleave', () => { yawT = 0; tiltT = 0.5; });
  let raf = 0, last = 0, on = false;
  const loop = (now: number) => {
    const dt = Math.min(0.05, (now - last) / 1000 || 0);
    last = now;
    rot += dt * 0.16;
    yaw += (yawT - yaw) * Math.min(1, dt * 3);
    tilt += (tiltT - tilt) * Math.min(1, dt * 3);
    place();
    raf = requestAnimationFrame(loop);
  };
  new IntersectionObserver((en) => {
    if (en[0].isIntersecting && !on) { on = true; last = performance.now(); raf = requestAnimationFrame(loop); }
    else if (!en[0].isIntersecting && on) { on = false; cancelAnimationFrame(raf); }
  }).observe(wrap);
}

/* ------------------------------------------------------------------ */
/* Platform switch (desktop / android)                                  */
/* ------------------------------------------------------------------ */
function setupPlatformSwitch() {
  const tabs = $$<HTMLButtonElement>('.platform-switch [role="tab"]');
  tabs.forEach((t) => t.addEventListener('click', () => {
    tabs.forEach((o) => {
      const sel = o === t;
      o.setAttribute('aria-selected', String(sel));
      o.tabIndex = sel ? 0 : -1;
      const p = document.getElementById(o.getAttribute('aria-controls')!);
      if (p) p.hidden = !sel;
    });
  }));
  tabs.forEach((t, j) => t.addEventListener('keydown', (e) => {
    if (e.key !== 'ArrowRight' && e.key !== 'ArrowLeft') return;
    const n = (j + 1) % tabs.length; tabs[n].focus(); tabs[n].click();
  }));
  tabs.forEach((t) => (t.tabIndex = t.getAttribute('aria-selected') === 'true' ? 0 : -1));
  if (os === 'android') $<HTMLButtonElement>('#pf-android-tab')?.click();
}

/* ------------------------------------------------------------------ */
/* Steps visuals                                                        */
/* ------------------------------------------------------------------ */
function setupSteps() {
  const g = $('.wave-bars');
  if (g) {
    const n = 23;
    let html = '';
    for (let i = 0; i < n; i++) {
      const env = Math.sin((i / (n - 1)) * Math.PI);
      const h = 10 + env * (30 + 26 * Math.abs(Math.sin(i * 1.7)));
      html += `<rect x="${i * 10.4 + 1}" y="${40 - h / 2}" width="5" height="${h}" rx="2.5" style="--i:${i}"/>`;
    }
    g.innerHTML = html;
  }
  // press the big keycaps when the step is visible
  const step = $('.step-keys');
  if (!step || reduced) return;
  const keys = $$('kbd', step);
  let timer = 0;
  new IntersectionObserver((en) => {
    if (en[0].isIntersecting) {
      let down = false;
      const tick = () => { down = !down; keys.forEach((k) => k.classList.toggle('down', down)); timer = window.setTimeout(tick, down ? 1600 : 1100); };
      timer = window.setTimeout(tick, 400);
    } else { clearTimeout(timer); keys.forEach((k) => k.classList.remove('down')); }
  }).observe(step);
}

/* ------------------------------------------------------------------ */
/* Style picker                                                         */
/* ------------------------------------------------------------------ */
const STYLE_OUT: Record<string, string> = {
  raw: 'so um I think we should push the launch to Friday, no wait, Thursday, and uh can you let the team know',
  'clean-natural': 'I think we should push the launch to Thursday. Can you let the team know?',
  'clean-formal': 'I think we should move the launch to Thursday. Could you please let the team know?',
  'clean-casual': "Think we should push the launch to Thursday. Can you let the team know?",
  'clean-lower': 'i think we should push the launch to thursday, can you let the team know',
  'polished-natural': "Let's push the launch to Thursday. Can you let the team know?",
  'polished-formal': 'I propose moving the launch to Thursday. Please inform the team.',
  'polished-casual': "Let's push the launch to Thursday. Can you give the team a heads-up?",
  'polished-lower': "let's push the launch to thursday, can you give the team a heads up",
};
const MODE_NOTE: Record<string, string> = {
  raw: 'Exact words. Only obvious transcription errors fixed. Tone doesn\u2019t apply.',
  clean: 'Removes fillers and false starts, fixes punctuation.',
  polished: 'Rewrites for clarity while keeping your meaning and voice.',
};

function setupStyler() {
  const out = $('#styler-text');
  const note = $('#styler-note');
  if (!out || !note) return;
  const state = { mode: 'clean', tone: 'natural' };
  const toneBtns = $$<HTMLButtonElement>('[data-seg="tone"] button');
  const render = () => {
    const key = state.mode === 'raw' ? 'raw' : `${state.mode}-${state.tone}`;
    toneBtns.forEach((b) => (b.disabled = state.mode === 'raw'));
    note.textContent = MODE_NOTE[state.mode];
    if (reduced) { out.textContent = STYLE_OUT[key]; return; }
    out.classList.add('swap');
    setTimeout(() => { out.textContent = STYLE_OUT[key]; out.classList.remove('swap'); }, 180);
  };
  $$('[data-seg]').forEach((group) => {
    const name = (group as HTMLElement).dataset.seg as 'mode' | 'tone';
    const btns = $$<HTMLButtonElement>('button', group);
    const select = (b: HTMLButtonElement) => {
      btns.forEach((o) => { o.setAttribute('aria-checked', String(o === b)); o.tabIndex = o === b ? 0 : -1; });
      state[name] = b.dataset.v!;
      render();
    };
    btns.forEach((b, j) => {
      b.tabIndex = b.getAttribute('aria-checked') === 'true' ? 0 : -1;
      b.addEventListener('click', () => select(b));
      b.addEventListener('keydown', (e) => {
        if (!['ArrowRight', 'ArrowLeft', 'ArrowDown', 'ArrowUp'].includes(e.key)) return;
        e.preventDefault();
        const d = e.key === 'ArrowRight' || e.key === 'ArrowDown' ? 1 : -1;
        let n = j;
        for (let k = 0; k < btns.length; k++) { n = (n + d + btns.length) % btns.length; if (!btns[n].disabled) break; }
        btns[n].focus(); select(btns[n]);
      });
    });
  });
}

/* ------------------------------------------------------------------ */
/* Command Mode                                                         */
/* ------------------------------------------------------------------ */
const CMD_OUT = [
  'Hey! Could you send the file over by tomorrow? I need it for the review. Thanks so much.',
  'क्या आप कल तक फ़ाइल भेज सकते हैं? मुझे रिव्यू के लिए इसकी ज़रूरत है।',
  'Please send the file by tomorrow for the review.',
];
function setupCommand() {
  const out = $('#cmd-after');
  if (!out) return;
  const chips = $$<HTMLButtonElement>('[data-cmd]');
  let t = 0;
  chips.forEach((c) => c.addEventListener('click', () => {
    chips.forEach((o) => o.setAttribute('aria-pressed', String(o === c)));
    const i = Number(c.dataset.cmd);
    out.setAttribute('lang', i === 1 ? 'hi' : 'en');
    clearTimeout(t);
    if (reduced) { out.textContent = CMD_OUT[i]; return; }
    out.classList.add('swap');
    t = window.setTimeout(() => { out.textContent = CMD_OUT[i]; out.classList.remove('swap'); }, 260);
  }));
}

/* ------------------------------------------------------------------ */
setupDownload();
setupNav();
setupReveal();
setupDemo();
setupOrbit();
setupPlatformSwitch();
setupSteps();
setupStyler();
setupCommand();
const idle = (window as any).requestIdleCallback || ((f: () => void) => setTimeout(f, 1));
idle(() => setupOrb(), { timeout: 600 });
