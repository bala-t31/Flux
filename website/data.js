// Made-up example usage for the phone. Everything on screen is added up from the same numbers,
// so totals, charts and lists always agree. Amounts are bytes, like in the app.
export const MB = 1048576, GB = 1073741824;
export const HOUR_NOW = 21, MINUTE_NOW = 41;

const g = {
  play: 'M8 5v14l11-7z', chat: 'M4 4h16v12H8l-4 4z', photo: 'M4 5h16v14H4zM8 15l3-4 2.500 3 1.500-2 3 4z',
  game: 'M7 8h10a4 4 0 0 1 4 4v3a2.500 2.500 0 0 1-4.600 1.400L15 15H9l-1.400 1.400A2.500 2.500 0 0 1 3 15v-3a4 4 0 0 1 4-4z',
  music: 'M10 4l9-1.500V15a3 3 0 1 1-2-2.800V7l-5 .9V17a3 3 0 1 1-2-2.800z', map: 'M12 2a7 7 0 0 0-7 7c0 5 7 13 7 13s7-8 7-13a7 7 0 0 0-7-7zm0 9.500A2.500 2.500 0 1 1 12 6.500a2.500 2.500 0 0 1 0 5z',
  web: 'M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18zm-1.500 2.400v4.100H5.600a7 7 0 0 1 4.900-4.100zm-4.900 9.100h4.900v4.100a7 7 0 0 1-4.900-4.100zm7.900 4.100v-4.100h4.900a7 7 0 0 1-4.900 4.100zm0-9.100V5.400a7 7 0 0 1 4.900 4.100z',
  mail: 'M3 5h18v14H3zM5 8l7 5 7-5V7l-7 4.500L5 7z', sys: 'M12 8a4 4 0 1 0 0 8 4 4 0 0 0 0-8zM10.500 2h3l.5 3h-4zM10.500 22h3l.5-3h-4zM2 10.500v3l3 .5v-4zM22 10.500v3l-3 .5v-4z',
};
// mob / wifi: share of a normal day. up: uploaded share. bg: background share. day: when it is used.
export const APPS = [
  { name: 'Video', pkg: 'com.example.video', c: '#ff453a', i: g.play, mob: .42, wifi: .56, up: .02, bg: .02, eve: 1 },
  { name: 'Photos', pkg: 'com.example.photos', c: '#bf5af2', i: g.photo, mob: .14, wifi: .13, up: .38, bg: .46, eve: 0 },
  { name: 'Chat', pkg: 'com.example.chat', c: '#30d158', i: g.chat, mob: .15, wifi: .07, up: .31, bg: .34, eve: 0 },
  { name: 'Game', pkg: 'com.example.game', c: '#ff9f0a', i: g.game, mob: .06, wifi: .13, up: .08, bg: .05, eve: 1 },
  { name: 'Music', pkg: 'com.example.music', c: '#ff375f', i: g.music, mob: .10, wifi: .04, up: .01, bg: .81, eve: 0 },
  { name: 'Browser', pkg: 'com.example.browser', c: '#64d2ff', i: g.web, mob: .07, wifi: .04, up: .07, bg: .06, eve: 0 },
  { name: 'Maps', pkg: 'com.example.maps', c: '#0a84ff', i: g.map, mob: .04, wifi: .01, up: .09, bg: .22, eve: 0 },
  { name: 'Mail', pkg: 'com.example.mail', c: '#ffd60a', i: g.mail, mob: .02, wifi: .02, up: .24, bg: .63, eve: 0 },
];
const DAY = 864e5;
const now = new Date();
export const TODAY = new Date(now.getFullYear(), now.getMonth(), now.getDate());
export const dayAt = back => new Date(TODAY.getFullYear(), TODAY.getMonth(), TODAY.getDate() - back);
export const backOf = d => Math.round((TODAY - d) / DAY);

let s = 20251;
const rnd = () => ((s = (s * 1103515245 + 12345) & 0x7fffffff) / 0x7fffffff);
export const DAYS = 912; // about two and a half years of history

const split = (total, key) => {
  const w = APPS.map(a => a[key] * (.55 + .9 * rnd())), sum = w.reduce((x, y) => x + y);
  const v = w.map(x => Math.floor(total * x / sum));
  v[0] += total - v.reduce((x, y) => x + y);
  return v;
};
export const HISTORY = Array.from({ length: DAYS }, (_, back) => {
  const wd = dayAt(back).getDay(), weekend = wd === 0 || wd === 6;
  let m = (weekend ? 2.2 : 3.7) * (.45 + 1.1 * rnd()), w = (weekend ? 5.6 : 2.9) * (.35 + 1.3 * rnd());
  if (rnd() < .06) { m *= 2.1; } if (rnd() < .05) { w *= .12; m *= .4; }
  if (back === 0) { m = 4.28; w = 3.16; }
  return { m: split(Math.round(m * GB), 'mob'), w: split(Math.round(w * GB), 'wifi') };
});
const sum = a => a.reduce((x, y) => x + y, 0);
export const dayTotal = back => { const d = HISTORY[back]; return d ? { m: sum(d.m), w: sum(d.w) } : { m: 0, w: 0 }; };

const MOB = [.4, .2, .1, .05, .05, .1, .5, 1.6, 3, 3.4, 2.6, 2.8, 4, 3.8, 3, 3.2, 3.6, 5, 5.4, 3.4, 2, 1.6, 1.2, .8];
const WIFI = [2, 1, .4, .1, .1, .1, .4, 1.2, .8, .4, .3, .3, .5, .5, .4, .5, .8, 1.6, 3, 5, 7, 8, 6.5, 4];
/** 24 bars of {m, w} for a day, or for one app on that day. */
export function hoursOf(back, app = -1) {
  const d = HISTORY[back]; if (!d) return Array.from({ length: 24 }, () => ({ m: 0, w: 0 }));
  const last = back === 0 ? HOUR_NOW : 23;
  const shape = (base, k) => {
    const v = base.map((x, h) => h > last ? 0 : x * (.5 + ((Math.sin((back + 3) * 12.9 + h * 78.2 + k * 37.7) * 43758.5) % 1 + 1) % 1));
    if (back === 0) v[HOUR_NOW] *= .6;
    const t = sum(v); return v.map(x => x / t);
  };
  const m = shape(MOB, 1), w = shape(WIFI, 2), tm = app < 0 ? sum(d.m) : d.m[app], tw = app < 0 ? sum(d.w) : d.w[app];
  return m.map((x, h) => ({ m: x * tm, w: w[h] * tw }));
}
/** Per-app totals over the last n days (from `end` days back), most used first. */
export function appsOver(n, net = 'all', end = 0) {
  return APPS.map((a, i) => {
    let m = 0, w = 0;
    for (let b = end; b < Math.min(end + n, DAYS); b++) { m += HISTORY[b].m[i]; w += HISTORY[b].w[i]; }
    if (net === 'm') w = 0; if (net === 'w') m = 0;
    const t = m + w;
    return { i, m, w, t, tx: t * a.up, rx: t * (1 - a.up), bg: t * a.bg };
  }).filter(x => x.t > 0).sort((x, y) => y.t - x.t);
}
/** Bytes used by app `i` this calendar month. */
export const monthOf = i => appsOver(TODAY.getDate()).find(x => x.i === i).t;

// ---- Text, the way util/Format.kt writes it ----
export const split2 = b => b >= 1024 * GB ? [(b / 1024 / GB).toFixed(2), 'TB'] : b >= GB ? [(b / GB).toFixed(2), 'GB']
  : b >= MB ? [(b / MB).toFixed(b / MB >= 100 ? 0 : 1), 'MB'] : [(b / 1024).toFixed(0), 'KB'];
export const bytes = b => split2(b).join(' ');
export const speed = b => b >= MB ? [(b / MB).toFixed(b / MB >= 10 ? 0 : 1), 'MB/s'] : [(b / 1024).toFixed(0), 'KB/s'];
export const hourLabel = h => h === 0 ? '12a' : h < 12 ? h + 'a' : h === 12 ? '12p' : h - 12 + 'p';
const f = o => new Intl.DateTimeFormat('en-GB', o);
const D1 = f({ weekday: 'short' }), D2 = f({ month: 'short' }), D3 = f({ month: 'long', year: 'numeric' });
export const wd = d => D1.format(d), mon = d => D2.format(d), monthYear = d => D3.format(d);
export const date = d => `${wd(d)}, ${d.getDate()} ${mon(d)}`;
