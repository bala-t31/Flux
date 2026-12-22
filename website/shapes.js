// The shapes the lights take. Every number comes from the same example data as the phone.
import { APPS, appsOver, dayTotal, dayAt, date, bytes, TODAY, monthOf } from './data.js';
const hex = c => [1, 3, 5].map(i => parseInt(c.slice(i, i + 2), 16) / 255), BLUE = hex('#0a84ff'), ICE = hex('#5fb4ff'), GREEN = hex('#30d158'), R = Math.random;
const make = (n, f) => { const d = new Float32Array(n * 8); for (let i = 0; i < n; i++) d.set(f(i, i / n), i * 8); return d; };
const gauss = () => (R() + R() + R() - 1.5) / 1.5;
const dust = (asp, c = BLUE) => [gauss() * asp * 9, gauss() * 8, -7 + R() * 14, .02 + R() * .03, ...c.map(x => x * .32), 0];

/** The logo's two arrows: one going up, one coming down. */
function arrows(n, asp) {
  const S = 240, c = document.createElement('canvas'); c.width = c.height = S; const x = c.getContext('2d', { willReadFrequently: true }); x.scale(S / 24, S / 24); x.fill(new Path2D('M8 3.500L3.500 8.500h3.250V20.500h2.500V8.500h3.250zM16 20.500l4.500-5h-3.250V3.500h-2.500v12H11.500z'));
  const px = x.getImageData(0, 0, S, S).data, on = []; for (let i = 0; i < S * S; i++) if (px[i * 4 + 3] > 120) on.push(i);
  const edge = on.filter(i => [1, -1, S, -S].some(k => px[(i + k * 2) * 4 + 3] < 120));
  return make(n, (i, f) => { if (f > .9) return dust(asp); const rim = f < .34, k = (rim ? edge : on)[Math.floor(R() * (rim ? edge : on).length)], X = (k % S + R()) / S * 24 - 12, Y = 12 - (Math.floor(k / S) + R()) / S * 24, up = X < 0; return [X * .4, Y * .4, rim ? (R() < .5 ? -.32 : .32) : gauss() * .36, rim ? .055 : .05 + R() * .05, ...(up ? ICE : BLUE).map(v => v * (rim ? 1 : .75)), (up ? 1 : -1) * (.5 + R())]; });
}

/** One ball of light per app, as big as what it used today. */
export function bubbles(tall) {
  const list = appsOver(1).map(a => ({ i: a.i, name: APPS[a.i].name, c: APPS[a.i].c, icon: APPS[a.i].i, day: a.t, month: monthOf(a.i), r: 0 })), max = Math.max(...list.map(a => a.day)); const wide = tall ? .62 : 1.3;
  list.forEach((a, k) => { a.r = .5 + 1.22 * Math.sqrt(a.day / max); const t = k * 2.4; a.x = Math.cos(t) * k * .5; a.y = Math.sin(t) * k * .4; });
  for (let s = 0; s < 500; s++) { for (const a of list) { a.x *= 1 - .012 / wide; a.y *= 1 - .012 * wide; } for (const a of list) for (const b of list) if (a !== b) { const dx = b.x - a.x, dy = b.y - a.y, d = Math.hypot(dx, dy) || .01, o = a.r + b.r + .2 - d; if (o > 0) { const k = o / d * .5; a.x -= dx * k; a.y -= dy * k; b.x += dx * k; b.y += dy * k; } } }
  const box = k => { const lo = Math.min(...list.map(a => a[k] - a.r)), hi = Math.max(...list.map(a => a[k] + a.r)); list.forEach(a => a[k] -= (lo + hi) / 2); return hi - lo; }; const w = box('x'), h = box('y'); return { list, w, h };
}
function apps(n, asp, b) {
  const sum = b.list.reduce((s, a) => s + a.r * a.r, 0), own = []; b.list.forEach((a, k) => { for (let m = Math.round(n * .92 * a.r * a.r / sum); m--;) own.push(k); });
  return make(n, i => { const k = own[i]; if (k === undefined) return dust(asp).fill(-1, 7); const a = b.list[k], z = 1 - 2 * R(), t = R() * 6.283, q = Math.sqrt(1 - z * z), shell = R() < .72, r = a.r * (shell ? 1 : Math.cbrt(R()) * .92), c = hex(a.c), v = shell ? .62 : .34; return [a.x + r * q * Math.cos(t), a.y + r * z, r * q * Math.sin(t), .04 + R() * .035, ...c.map(x => x * v), k]; });
}

/** Three years as a spiral, one step for each day, the first day in the middle. */
export const YEARS = 1095;
function years(n, asp) {
  return make(n, (i, f) => { if (f > .95) { const d = dust(asp); d[7] = -1; return d; } const o = Math.sqrt(R()), day = Math.floor(o * YEARS), k = day / YEARS, a = k * 6.283 * 7.5, r = .5 + 4.3 * k, t = dayTotal((YEARS - day) % 900), use = Math.min(1, (t.m + t.w) / 16e9), h = gauss() * .1 + R() * use * .9, first = day < 30, c = first ? [1, 1, 1] : t.m > t.w ? BLUE : [.15, .62, .95]; return [Math.cos(a) * r + gauss() * .05, h, Math.sin(a) * r + gauss() * .05, .045 + .04 * R(), ...c.map(v => v * (.45 + .7 * use)), k]; });
}

/** The last weeks as a calendar, like the one in Flux's History. */
export function calendar(tall) {
  const weeks = tall ? 15 : 26, end = 7 - (TODAY.getDay() || 7), days = []; let max = 0;
  for (let i = 0; i < weeks * 7; i++) { const back = weeks * 7 - 1 - i - end; if (back < 0) continue; const t = dayTotal(back), used = t.m + t.w, w = Math.floor(i / 7) - (weeks - 1) / 2, d = i % 7 - 3; max = Math.max(max, used); days.push({ used, text: date(dayAt(back)), amount: bytes(used), x: tall ? d : w, y: tall ? -w : -d }); }
  days.forEach(d => d.f = d.used / max); return days;
}
function tiles(n, asp, days) {
  const each = Math.floor(n * .96 / days.length), side = Math.ceil(Math.sqrt(each));
  return make(n, i => { const k = Math.floor(i / each); if (k >= days.length) return dust(asp).fill(-1, 7); const d = days[k], j = i % each; let x = (j % side + .5) / side - .5, y = (Math.floor(j / side) + .5) / side - .5; const c = Math.max(0, Math.abs(x) + Math.abs(y) - .8); x -= Math.sign(x) * c * .5; y -= Math.sign(y) * c * .5; const v = .1 + .8 * d.f * d.f; return [d.x + x * .8, d.y + y * .8, d.f * .7 * R(), .1, .05 * v + .16 * v * v, .46 * v + .12 * v * v, v, k]; });
}

/** Two streams that start as one braid and part: mobile data in blue, Wi-Fi in green. */
const streams = n => make(n, (i, f) => { const s = i % 2 ? 1 : -1, w = gauss(); return [R() * 2 - 1, w * w * w * 1.5 + gauss() * .22, gauss() * .5, .03 + R() * R() * .07, ...(s < 0 ? BLUE : GREEN).map(v => v * (.3 + R() * .5)), s]; });

/** Rings of data around the phone: the quota ring from the app. */
const rings = (n, asp) => make(n, (i, f) => { if (f > .86) return dust(asp); const out = f < .56, r = (out ? 4.9 : 3.9) + gauss() * .16, a = R() * 6.283, on = out ? a < 4.46 : a < 2.9, c = out ? BLUE : GREEN; return [Math.sin(a) * r, Math.cos(a) * r, gauss() * .22, .035 + R() * .035, ...c.map(v => v * (on ? .7 : .12)), 0]; });

/** room: on tall screens, the free band [top, bottom] in pixels that each scene's words leave for the picture. */
export function buildShapes(n, W, H, room) {
  const asp = W / H, tall = W < H * .95, half = 5 * asp, bub = bubbles(tall), days = calendar(tall), side = tall ? 0 : half * .45, mid = id => 5 - (room[id][0] + room[id][1]) / 2 * 10 / H, high = id => (room[id][1] - room[id][0]) * 10 / H, fit = (id, w, h) => tall ? Math.min(half * 1.84 / w, high(id) / h) : Math.min(half * (id === 'days' ? 1.72 : .94) / w, (id === 'days' ? 5.4 : 8) / h);
  const S = {
    hero: { mode: 1, data: arrows(n, asp), rot: [0, -.32], sway: .22, off: [side, tall ? mid('hero') : -.1, 0, tall ? fit('hero', 8, 8) : .88] },
    apps: { mode: 2, data: apps(n, asp, bub), rot: [0, 0], off: [side, tall ? mid('apps') : 0, 0, fit('apps', bub.w, bub.h)] },
    years: { mode: 3, data: years(n, asp), rot: [.62, 0], spin: .05, off: [side * .92, tall ? mid('years') : .1, 0, tall ? Math.min(half * .19, high('years') / 7) : Math.min(1, half * .108)] },
    days: { mode: 4, data: tiles(n, asp, days), rot: tall ? [-.12, 0] : [-.3, 0], off: [0, tall ? mid('days') : .9, 0, tall ? fit('days', 7.4, 15.6) : fit('days', 26.5, 9)] },
    nets: { mode: 5, data: streams(n), rot: [0, 0], off: [0, tall ? mid('nets') : .3, 0, tall ? Math.min(1, high('nets') / 5.4) : 1] },
    phone: { mode: 0, data: rings(n, asp), rot: [0, 0], sway: .3, off: [tall ? 0 : half * .42, tall ? mid('phone') : 0, tall ? 0 : -1.5, tall ? Math.min(half * .195, .9) : 1.04] },
    get: { mode: 1, data: arrows(n, asp), rot: [0, 0], sway: .5, off: [0, tall ? mid('get') : 2.1, 0, tall ? fit('get', 8.6, 8.6) : .52] },
  };
  return { S, bub, days, tall };
}
