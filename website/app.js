// The story: scrolling moves the swarm from shape to shape and the words along with it.
import { createField } from './field.js';
import { buildShapes, YEARS } from './shapes.js';
import { dayTotal, bytes, GB } from './data.js';
import { createPhone, FEATURES } from './phone.js';
const $ = s => document.querySelector(s), root = document.documentElement, clamp = (x, a = 0, b = 1) => Math.min(b, Math.max(a, x)), smooth = (a, b, x) => { x = clamp((x - a) / (b - a)); return x * x * (3 - 2 * x); }, el = (tag, html, to) => { const e = document.createElement(tag); e.innerHTML = html; if (tag === 'button') e.type = 'button'; to.append(e); return e; };

// ---- The phone and its list of features
const device = $('#device'), list = $('#list'), line = $('#line'), phone = createPhone(); device.append(phone.el); let feature = -1, jump = null;
const tabs = FEATURES.map(([id, name], i) => { const b = el('button', name, list); b.setAttribute('role', 'tab'); b.id = 'f-' + id; b.setAttribute('aria-controls', 'device'); b.onclick = () => jump ? jump(i) : show(i); return b; });
function show(i) { if (i === feature) return; feature = i; device.classList.remove('using'); phone.go(FEATURES[i][0]); line.textContent = FEATURES[i][2]; device.setAttribute('aria-labelledby', tabs[i].id); tabs.forEach((b, j) => { b.setAttribute('aria-selected', i === j); b.tabIndex = i === j ? 0 : -1; }); const b = tabs[i]; list.scrollTo({ left: b.offsetLeft + b.offsetWidth / 2 - list.clientWidth / 2, behavior: 'smooth' }); }
list.addEventListener('keydown', e => { const d = { ArrowRight: 1, ArrowDown: 1, ArrowLeft: -1, ArrowUp: -1 }[e.key]; if (!d) return; e.preventDefault(); const b = tabs[(feature + d + tabs.length) % tabs.length]; b.focus({ preventScroll: true }); b.click(); });
device.addEventListener('click', () => device.classList.add('using')); // it scrolls inside only once it has been tapped
const scale = (s, h) => { phone.el.style.setProperty('--s', s); phone.el.style.setProperty('--h', Math.round(h)); };
function plain() { root.classList.remove('live'); jump = null; device.style.cssText = ''; device.inert = false; phone.light(1); scale(Math.min(.86, (root.clientWidth - 40) / 438), 892); show(Math.max(0, feature)); }

if (root.classList.contains('live')) try { start(); } catch (e) { console.error(e); plain(); } else plain();

function start() {
  const small = Math.min(innerWidth, innerHeight) < 760, field = createField($('#gl'), small ? 15000 : 30000);
  // Each scene: its name and how many screens of scrolling it gets
  const scenes = [['hero', 1], ['apps', 1.5], ['years', 1.7], ['days', 1.5], ['nets', 1.5], ['phone', 3.2], ['get', .6]].map(([id, len]) => ({ id, len, el: $('#' + id) })); let at = 0; for (const s of scenes) { s.at = at; at += s.len; } const END = at, by = Object.fromEntries(scenes.map(s => [s.id, s]));
  let W, H, tall, quality = 1, world, shapeAt = ''; const mouse = { x: 0, y: 0, sx: 0, sy: 0, px: 9, py: 9 };
  const F0 = .35, F1 = 2.75, featureY = i => by.phone.at + F0 + (i + .5) / FEATURES.length * (F1 - F0);
  jump = i => scrollTo({ top: featureY(i) * H }); const drop = { x: 0, y: 0 };
  let balls = [], ball = -1, day = -1, held = -1;

  function resize(force) {
    const w = root.clientWidth, h = innerHeight; if (!force && w === W && Math.abs(h - H) < 130 && matchMedia('(pointer: coarse)').matches) return; // the address bar hiding is not a new size
    const keep = H ? scrollY / H : 0; W = w; H = h; root.style.setProperty('--vh', H + 'px'); $('#run').style.height = (END + 1) * H + 'px'; if (keep && force !== 'quality') scrollTo(0, keep * H);
    field.size(W, H, Math.min(devicePixelRatio, small ? 2 : 1.75) * quality);
    if (shapeAt !== W + ',' + H || force === true) { shapeAt = W + ',' + H; const room = {}; for (const s of scenes) { const w = s.el.querySelector('.words'), base = parseFloat(getComputedStyle(w).bottom) || 0; room[s.id] = [80, Math.max(230, H - base - w.offsetHeight - 14)]; } show(Math.max(0, feature)); room.phone = [line.closest('.words').offsetTop + line.offsetTop + line.offsetHeight + 12, H - 12]; world = buildShapes(field.count, W, H, room); tall = world.tall; field.set(scenes.map(s => world.S[s.id])); ball = day = held = -1;
      $('#balls').textContent = ''; balls = world.bub.list.map((a, i) => { const b = el('button', `<div><svg viewBox="0 0 24 24" aria-hidden="true"><path fill-rule="evenodd" d="${a.icon}"/></svg><b>${a.name}</b><span></span></div>`, $('#balls')); b.note = b.querySelector('span'); b.note.textContent = bytes(a.day); b.onclick = () => { ball = ball === i ? -1 : i; balls.forEach((x, j) => { x.note.textContent = j === ball ? bytes(world.bub.list[j].month) : bytes(world.bub.list[j].day); x.setAttribute('aria-pressed', j === ball); }); tipOf(); }; return b; }); tipOf(); }
    const top = tall ? line.closest('.words').offsetTop + line.offsetTop + line.offsetHeight + 12 : 84, room = H - top - (tall ? 12 : 26); let h1 = 892, s = Math.min(room / 918, 1);
    if (tall) { s = Math.min((W - 24) / 438, 1.05); h1 = clamp(room / s - 26, 860, 892); s = Math.min(s, room / (h1 + 26)); /* always a real phone's proportions */ }
    scale(s, h1); drop.x = tall ? (W - 438 * s) / 2 : W * .71 - 219 * s; drop.y = top; device.style.left = drop.x + 'px'; device.style.top = top + 'px';
  }
  const tip = $('#apps .tip'); function tipOf() { tip.textContent = ball < 0 ? 'Tap one to see its month.' : `${world.bub.list[ball].name} used ${bytes(world.bub.list[ball].month)} this month.`; }

  // ---- Mobile data and Wi-Fi switches
  const T = dayTotal(0), nets = [['Mobile data', T.m, 'var(--blue)'], ['Wi‑Fi', T.w, 'var(--green)']].map(([name, used, c]) => { const n = { on: true, k: 1, used }, b = el('button', `${name}<span>${bytes(used)}</span><i style="--c:${c}"></i>`, $('#nets-sw')); b.setAttribute('aria-pressed', true); b.onclick = () => { n.on = !n.on; b.setAttribute('aria-pressed', n.on); }; return n; });

  // ---- Pointer
  addEventListener('pointermove', e => { mouse.x = e.clientX / W * 2 - 1; mouse.y = 1 - e.clientY / H * 2; if (e.pointerType === 'mouse') { mouse.px = mouse.x; mouse.py = mouse.y; if (now === 'days') day = dayUnder(e.clientX, e.clientY); } });
  document.addEventListener('pointerleave', () => { mouse.px = mouse.py = 9; day = -1; });
  addEventListener('click', e => { if (now !== 'days' || e.target.closest('a,button')) return; const i = dayUnder(e.clientX, e.clientY); held = i === held ? -1 : i; });
  const shift = () => [mouse.sx * .07, -mouse.sy * .05], spot = (s, p) => field.place(world.S[s], p, shift(), W, H);
  function dayUnder(x, y) { let best = -1, near = 1; world.days.forEach((d, i) => { const [a, b, k] = spot('days', [d.x, d.y, 0]), r = Math.max(Math.abs(a - x), Math.abs(b - y)) / (k * world.S.days.off[3] * .62); if (r < near) { near = r; best = i; } }); return best; }

  // ---- One frame
  let now = 'hero', t = 0, S = scrollY, last = 0, slow = 0, frames = 0, lit = ''; const memo = new Map(), write = (e, v) => { if (memo.get(e) !== v) { memo.set(e, v); e.textContent = v; } };
  function step(dt) {
    t += dt; S += (scrollY - S) * (1 - Math.exp(-11 * dt)); if (Math.abs(scrollY - S) < .3) S = scrollY; const g = Math.min(S / H, END); mouse.sx += (mouse.x - mouse.sx) * (1 - Math.exp(-4 * dt)); mouse.sy += (mouse.y - mouse.sy) * (1 - Math.exp(-4 * dt));
    let mix = 0; scenes.forEach((s, i) => { if (!i) return; mix += smooth(s.at - .5, s.at + .12, g); }); const near = Math.round(mix); now = scenes[near].id;
    scenes.forEach((s, i) => { const end = s.at + s.len, a = i ? smooth(s.at - .12, s.at + .16, g) : 1, b = i < scenes.length - 1 ? smooth(end - .52, end - .24, g) : 0, o = Math.round(a * (1 - b) * 100) / 100; if (memo.get(s) === o) return; memo.set(s, o); s.el.classList.toggle('on', o > 0); s.el.inert = o < .5; s.el.style.setProperty('--o', o); s.el.style.setProperty('--y', ((1 - a) * 40 - b * 40).toFixed(1) + 'px'); });
    const grow = smooth(by.years.at - .1, by.years.at + 1.05, g), days = Math.round(grow * YEARS); if (memo.get(by.years) > 0) write($('#count'), days.toLocaleString('en-US'));
    if (memo.get(by.apps) > 0) world.bub.list.forEach((a, i) => { const [x, y, k] = spot('apps', [a.x, a.y + Math.sin(t * .7 + i * 1.9) * .1, 0]), r = a.r * k * world.S.apps.off[3], b = balls[i]; b.style.width = b.style.height = Math.max(44, r * 1.9) + 'px'; b.style.transform = `translate(${x.toFixed(1)}px,${y.toFixed(1)}px) translate(-50%,-50%)`; b.classList.toggle('s', r < 52); });
    const d = now === 'days' ? day >= 0 ? day : held : -1; { const c = $('#day'); c.classList.toggle('in', d >= 0); if (d >= 0) { const v = world.days[d], [x, y, k] = spot('days', [v.x, v.y, 0]); write(c.firstElementChild, v.text); write(c.lastElementChild, v.amount); const half = c.offsetWidth / 2 + 10; c.style.transform = `translate(${clamp(x, half, W - half).toFixed(1)}px,${Math.max(140, y - k * world.S.days.off[3] * .7).toFixed(1)}px) translate(-50%,-100%)`; } }
    for (const n of nets) n.k += (n.on - n.k) * (1 - Math.exp(-6 * dt)); if (now === 'nets') { write($('#sum'), (nets.reduce((s, n) => s + n.used * (Math.abs(n.k - n.on) < .004 ? +n.on : n.k), 0) / GB).toFixed(2) + ' GB'); write($('#sumOf'), nets[0].on ? nets[1].on ? 'today' : 'mobile data today' : nets[1].on ? 'Wi‑Fi today' : 'both off'); }
    { const p = g - by.phone.at, up = smooth(-.3, .22, p) * (1 - smooth(2.72, 3.05, p)); if (p > -.4) show(clamp(Math.floor((p - F0) / (F1 - F0) * FEATURES.length), 0, FEATURES.length - 1)); if (memo.get(device) !== up) { memo.set(device, up); phone.light(smooth(.6, 1, up)); device.inert = up < .9; } device.style.transform = `perspective(1600px) translate3d(0,${((1 - up) * H * .5).toFixed(1)}px,0) rotateX(${((1 - up) * 24).toFixed(2)}deg) rotateY(${(tall ? 0 : mouse.sx * 5 - 5 * (1 - up)).toFixed(2)}deg)`; }
    field.draw(mix, { t, sel: now === 'apps' ? ball : d, grow: grow * 1.03, net: nets.map(n => n.k), shift: shift(), push: now === 'days' || now === 'apps' ? [9, 9] : [mouse.px, mouse.py] });
    if (lit !== now) { lit = now; root.classList.toggle('tuck', now === 'phone'); const k = { days: 'years' }[now] || now; document.querySelectorAll('.top nav a').forEach(a => a.classList.toggle('on', a.hash === '#' + k)); }
  }
  const stops = { hero: 0, apps: by.apps.at + .4, years: by.years.at + 1.1, days: by.days.at + .5, nets: by.nets.at + .5, phone: featureY(0), get: END };
  document.querySelectorAll('a[href^="#"]').forEach(a => a.addEventListener('click', e => { const to = stops[a.hash.slice(1)]; if (to !== undefined) { e.preventDefault(); scrollTo({ top: to * H, behavior: 'smooth' }); } }));
  const frame = ms => {
    requestAnimationFrame(frame); if (document.hidden || scrollY > (END + 1.05) * H || window.__flux.lock) { last = ms; return; } const dt = Math.min(.05, (ms - last) / 1000); last = ms;
    if (++frames > 40) { slow = slow * .95 + (dt > .024 ? .05 : 0); if (slow > .6 && quality > .5) { quality *= .8; slow = frames = 0; resize('quality'); } } // a phone that struggles gets fewer pixels
    step(dt);
  };
  window.__flux = { step, by, END, stops, spot, featureY, get world() { return world; }, get at() { return [now, S / H]; } };
  resize(true); addEventListener('resize', () => resize()); document.fonts?.ready.then(() => resize(true)); requestAnimationFrame(frame);
}
