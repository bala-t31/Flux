// The Flux app, rebuilt from its own code (ui/screens, ui/components, ui/theme) as a working phone.
import { ICONS } from './icons.js';
import * as D from './data.js';
const { GB, MB, bytes, APPS, TODAY } = D;

const ic = (n, s = 24, st = '') => `<svg class="ic" viewBox="0 0 24 24" width="${s}" height="${s}" style="${st}" aria-hidden="true"><path d="${ICONS[n][1]}"/></svg>`;
const appIcon = (a, s = 40) => `<span class="aic" style="--c:${a.c};width:${s}px;height:${s}px"><svg viewBox="0 0 24 24" width="${s * .56}" height="${s * .56}" aria-hidden="true"><path fill-rule="evenodd" d="${a.i}"/></svg></span>`;
const card = (h, cls = '', attr = '') => `<div class="card ${cls}" ${attr}>${h}</div>`;
const btn = (act, h, cls = '', label = '') => `<button type="button" class="${cls}" data-act="${act}"${label ? ` aria-label="${label}"` : ''}>${h}</button>`;
const head = (t, r = '', act = '') => `<div class="ct"><b>${t}</b>${r ? act ? btn(act, r, 'link') : `<span>${r}</span>` : ''}</div>`;
const cap = (t, cls = '') => `<p class="cap ${cls}">${t}</p>`;
const label = t => `<p class="lab sec">${t}</p>`;
const legend = `<div class="leg"><i style="background:var(--acc)"></i>Mobile<i style="background:var(--wifi)"></i>Wi-Fi</div>`;
const seg = (act, o, sel) => `<div class="seg" style="--n:${o.length};--p:${sel}"><i></i>${o.map((x, i) => `<button type="button" data-act="${act}:${i}" aria-pressed="${i === sel}">${x}</button>`).join('')}</div>`;
const sw = (act, on, l) => `<button type="button" class="sw" role="switch" aria-checked="${!!on}" aria-label="${l}" data-act="${act}"><i></i></button>`;
const swRow = (act, t, sub, on) => `<div class="row"><div><p>${t}</p>${sub ? cap(sub) : ''}</div>${sw(act, on, t)}</div>`;
const actRow = (act, t, sub = '', v = '') => btn(act, `<div><p>${t}</p>${sub ? cap(sub) : ''}</div>${v ? `<span class="sub">${v}</span>` : ''}${ic('chevron_right', 16, 'color:var(--t3)')}`, 'row');
const banner = (act, icon, t, sub, a) => btn(act, `<span class="badge">${ic(icon, 20)}</span><div><b>${t}</b>${cap(sub)}</div><span class="a">${a}</span>`, 'banner');
const grid = items => card(`<div class="grid">${items.map(([l, v]) => `<div>${cap(l)}<p class="gv">${v}</p></div>`).join('')}</div>`);
const share = (f, c = 'var(--acc)') => `<div class="share"><i style="width:${Math.max(1.6, f * 100)}%;background:${c}"></i></div>`;
const big = b => { const [v, u] = D.split2(b); return `<span class="bigv">${v}</span><span class="unit">${u}</span>`; };
const appRow = (a, v, f, sub, c) => btn('app:' + a.i, `${appIcon(APPS[a.i])}<div><p class="n"><b>${APPS[a.i].name}</b><span>${v}</span></p>${share(f, c)}${cap(sub)}</div>`, 'app');

/** Stacked bars: mobile below, Wi-Fi above. Tap one to select it, the rest dim. */
function bars(id, list, labels, { sel = null, every = 1, h = 160, tap = true, hi = -1 } = {}) {
  const max = Math.max(1, ...list.map(x => x.m + x.w));
  return `<div class="chart${sel != null ? ' has' : ''}" style="height:${h}px">${list.map((x, i) => {
    const t = x.m + x.w, p = t / max * 100, on = i === sel || i === hi;
    const inner = `<i style="height:${t ? Math.max(p, 4) : 0}%"><u style="height:${t ? x.w / t * 100 : 0}%"></u></i>`;
    return tap ? `<button type="button" class="${on ? 'on' : ''}" data-act="bar:${id}:${i}" aria-label="${labels.full ? labels.full(i) : labels[i] || i}, ${bytes(t)}">${inner}</button>` : `<span class="${on ? 'on' : ''}">${inner}</span>`;
  }).join('')}</div>${labels.length ? `<div class="labs">${labels.map((l, i) => `<span class="${i === sel ? 'on' : ''}">${i % every ? '' : l}</span>`).join('')}</div>` : ''}`;
}
const HL = Array.from({ length: 24 }, (_, h) => D.hourLabel(h));
const ring = (a, b, size, w, ca = 'var(--acc)', cb = 'var(--wifi)') => {
  const r = (size - w) / 2, c = 2 * Math.PI * r, o = `cx="${size / 2}" cy="${size / 2}" r="${r}" fill="none" stroke-width="${w}"`;
  const arc = (f, at, col) => f > .004 ? `<circle ${o} stroke="${col}" stroke-linecap="round" stroke-dasharray="${c * f} ${c}" transform="rotate(${-90 + 360 * at} ${size / 2} ${size / 2})"/>` : '';
  return `<svg class="ring" width="${size}" height="${size}" aria-hidden="true"><circle ${o} stroke="var(--fill)" opacity=".6"/>${arc(b, a, cb)}${arc(a, 0, ca)}</svg>`;
};
const total = x => x.m + x.w;
const add = l => l.reduce((a, x) => ({ m: a.m + x.m, w: a.w + x.w }), { m: 0, w: 0 });

export const FEATURES = [
  ['today', 'Today', 'Today at a glance, hour by hour.'],
  ['history', 'History', 'Look back over weeks, months and years.'],
  ['apps', 'Apps', 'Every app, and what it did in the background.'],
  ['insights', 'Insights', 'Find your habits and your busiest hours.'],
  ['plan', 'Data plan', 'Know if you will run out, before you do.'],
  ['live', 'Live speed', 'See your speed second by second.'],
  ['test', 'Speed test', 'Test your connection and keep every result.'],
  ['wifi', 'Wi‑Fi by network', 'Home, office or hotspot, each on its own.'],
  ['widgets', 'Widgets', 'Your numbers on the home screen.'],
  ['backup', 'Backup', 'Keep your history when you change phones.'],
];

export function createPhone() {
  const el = document.createElement('div');
  el.className = 'phone';
  el.innerHTML = `<div class="glass"><div class="screen" data-theme="dark">
    <div class="sbar"><span>${(D.HOUR_NOW + 11) % 12 + 1}:${D.MINUTE_NOW}</span><span class="spd"><b>2.4</b>MB/s</span><i></i>
      <svg viewBox="0 0 24 24" width="17" height="17"><path d="${ICONS.wifi[1]}"/></svg><svg viewBox="0 0 24 24" width="16" height="16"><path d="M2 22h20V2z"/></svg><svg viewBox="0 0 12 20" width="10" height="17"><path d="M4 0h4v2h2.500A1.500 1.500 0 0 1 12 3.500v15a1.500 1.500 0 0 1-1.500 1.500h-9A1.500 1.500 0 0 1 0 18.500v-15A1.500 1.500 0 0 1 1.500 2H4z"/></svg></div>
    <div class="app"><div class="glow"></div><div class="page" tabindex="-1"></div><div class="tabs"></div></div>
    <div class="over"></div><div class="home"></div><div class="nav"></div>
  </div><div class="off"></div><div class="cam"></div></div><i class="k1"></i><i class="k2"></i>`;
  const $ = q => el.querySelector(q), screen = $('.screen'), page = $('.page'), tabs = $('.tabs'), over = $('.over'), home = $('.home');

  const st = {
    tab: 0, stack: [], home: false, sel: {}, mode: 0, off: 0, range: 0, net: 0, span: 1, theme: 2, accent: 0, out: new Set(),
    plan: { type: 1, quota: 6144, reset: 0, cycle: 1, start: 9, valid: 28, price: 349 },
    set: { haptics: 1, live: 1, notif: 1, lock: 0, warn: 1, limit: 1, rech: 1, wifi: 1, auto: 1 }, warnAt: 85, backed: 'Today, 3:12 AM',
  };
  const ACC = [['Flux', '#0a84ff', '#007aff'], ['Mint', '#32d74b', '#1fa347'], ['Crimson', '#ff3b47', '#e0192b'], ['Solar', '#ffc21a', '#d99a00'], ['Violet', '#bf5af2', '#9f44d3'], ['Ice', '#64d2ff', '#0a95c8'], ['Titanium', '#e5e5ea', '#3a3a3c']];

  // Totals without the apps you left out, as the app does.
  const day = b => { const d = D.HISTORY[b]; if (!d) return { m: 0, w: 0 }; let m = 0, w = 0; APPS.forEach((_, i) => { if (!st.out.has(i)) { m += d.m[i]; w += d.w[i]; } }); return { m, w }; };
  const hours = b => { const h = D.hoursOf(b), t = D.dayTotal(b), d = day(b); return h.map(x => ({ m: t.m ? x.m * d.m / t.m : 0, w: t.w ? x.w * d.w / t.w : 0 })); };
  const apps = (n, net, end) => D.appsOver(n, net, end).filter(x => !st.out.has(x.i));

  const planOf = () => {
    const p = st.plan; if (!p.type) return null;
    const quota = p.quota * MB, minutes = D.HOUR_NOW * 60 + D.MINUTE_NOW;
    let used, elapsed, len;
    if (p.type === 1) {
      const h = hours(0), y = hours(1), r = p.reset; len = 1440; elapsed = (minutes - r + 1440) % 1440 || 1;
      const part = (arr, from, to) => arr.reduce((a, x, i) => a + x.m * Math.max(0, Math.min(to, i * 60 + 60) - Math.max(from, i * 60)) / 60, 0);
      used = r <= minutes ? (r ? part(h, r, 1440) : day(0).m) : day(0).m + part(y, r, 1440);
    } else {
      const c = p.cycle, dim = (y, m) => new Date(y, m + 1, 0).getDate(), y = TODAY.getFullYear(), m = TODAY.getMonth();
      let a = new Date(y, m, Math.min(c, dim(y, m))); if (a > TODAY) a = new Date(y, m - 1, Math.min(c, dim(y, m - 1)));
      const e = new Date(a.getFullYear(), a.getMonth() + 1, Math.min(c, dim(a.getFullYear(), a.getMonth() + 1)));
      const n = D.backOf(a); used = 0; for (let b = 0; b <= n; b++) used += day(b).m; elapsed = n * 1440 + minutes; len = Math.round((e - a) / 6e4);
    }
    const left = len - elapsed, d = Math.floor(left / 1440), hh = Math.floor(left / 60) % 24;
    return { quota, used, frac: used / quota, reset: d ? `${d}d ${hh}h` : hh ? `${hh}h ${left % 60}m` : `${left % 60}m`, proj: used * len / elapsed, runAt: used < quota && used * len / elapsed > quota ? elapsed * quota / used - elapsed : 0, minutes };
  };
  const clock = m => { m = Math.round(m) % 1440; return `${(Math.floor(m / 60) + 11) % 12 + 1}:${String(m % 60).padStart(2, '0')} ${m < 720 ? 'AM' : 'PM'}`; };
  const packLeft = () => st.plan.valid - st.plan.start;

  const tab = [
    () => { // Today
      const t = day(0), tt = total(t), h = hours(0), s = st.sel.today, y = total(day(1)), p = planOf(), list = apps(1), diff = Math.round((tt - y) / y * 100);
      const col = !p ? '' : p.frac >= 1 ? 'var(--red)' : p.frac >= st.warnAt / 100 ? 'var(--amb)' : 'var(--acc)';
      const rx = n => list.reduce((a, x) => a + (n === 'm' ? x.m : x.w) * (1 - APPS[x.i].up), 0);
      const tile = (l, i, c, v, r) => `<div class="net" style="--c:${c}"><p class="cap">${ic(i, 16, `color:${c}`)}${l}</p><p class="gv">${bytes(v)}</p><p class="cap">↓ ${bytes(r)}&ensp;↑ ${bytes(v - r)}</p></div>`;
      return title('Today', D.date(TODAY), btn('settings', ic('settings', 19), 'round', 'Settings'))
        + card(`<div class="hero"><div><p class="lab">USED TODAY</p>${big(tt)}</div><div class="rw">${ring(t.m / tt, t.w / tt, 84, 11)}${ic('flux', 24, 'color:var(--t2)')}</div></div>
          <div class="nets">${tile('Mobile data', 'mobile', 'var(--acc)', t.m, rx('m'))}${tile('Wi-Fi', 'wifi', 'var(--wifi)', t.w, rx('w'))}</div>`, 'p22')
        + (p ? btn('plan', `<div class="plan"><div class="rw">${ring(Math.min(1, p.frac), 0, 92, 12, col)}<span><b class="gv">${Math.floor(p.frac * 100)}%</b><small class="cap">used</small></span></div><div>
          <p class="lab">${st.plan.type === 1 ? 'DAILY QUOTA' : 'THIS CYCLE'}</p><p class="ttl" style="${p.frac >= 1 ? 'color:var(--red)' : ''}">${p.frac >= 1 ? `Over by ${bytes(p.used - p.quota)}` : `${bytes(p.quota - p.used)} left`}</p>${cap(`${bytes(p.used)} of ${bytes(p.quota)}`)}<div style="height:6px"></div>${cap(`Resets in ${p.reset}`)}</div></div>
          <p class="cap" style="margin-top:14px;color:${p.frac >= 1 ? 'var(--red)' : p.runAt ? 'var(--amb)' : 'var(--acc)'}">${p.frac >= 1 ? "You're over your quota. Mobile data may be slowed or charged." : p.runAt ? `At this pace you'll run out at ${clock(p.minutes + p.runAt)}.` : `On track — about ${bytes(p.proj)} by the reset.`}</p>${packLeft() >= 0 ? cap(`Pack ends in ${packLeft()} days.`) : ''}`, 'card') : banner('plan', 'plan', 'Add your data plan', 'Get a daily quota ring, a forecast and alerts before you run out.', 'Set up'))
        + card((s != null ? head(`${HL[s]} – ${HL[(s + 1) % 24]}`, bytes(total(h[s]))) + cap(`Mobile ${bytes(h[s].m)} · Wi-Fi ${bytes(h[s].w)}`) : head('Hour by hour', bytes(tt)) + cap(diff >= 0 ? `${diff}% more than all of yesterday` : `${-diff}% less than all of yesterday`)) + '<div style="height:14px"></div>' + bars('today', h, HL, { sel: s, every: 6, h: 130 }) + legend, 'p18')
        + card(head('Top apps today', 'See all', 'tab:2') + '<div style="height:6px"></div>' + list.slice(0, 5).map(a => appRow(a, bytes(a.t), a.t / list[0].t, `↓ ${bytes(a.rx)}&ensp;↑ ${bytes(a.tx)}`)).join(''), 'p18')
        + btn('live', `<div class="ct"><div><b>Live speed</b>${cap('Wi-Fi · tap for speed test')}</div><div class="spds"><span class="ld" style="color:var(--acc)"></span><span class="lu" style="color:var(--wifi)"></span></div></div>`, 'card p18')
        + `<p class="cap mid">History saved · last update 9:40 PM</p>`;
    },
    () => { // History
      const s = st.sel.hist, m = st.mode, o = st.off; let list, labs, dates, ttl, every = 1, prev;
      if (m === 0) {
        const back = i => -o * 7 + 6 - i; dates = [...Array(7)].map((_, i) => D.dayAt(back(i))); list = dates.map((_, i) => day(back(i))); prev = add([...Array(7)].map((_, i) => day(back(i) + 7)));
        labs = dates.map(d => D.wd(d).slice(0, 2)); ttl = o ? `${D.date(dates[0])} – ${D.date(dates[6])}` : 'Last 7 days';
      } else if (m === 1) {
        const a = new Date(TODAY.getFullYear(), TODAY.getMonth() + o, 1), n = new Date(a.getFullYear(), a.getMonth() + 1, 0).getDate(), pn = new Date(a.getFullYear(), a.getMonth(), 0).getDate();
        dates = [...Array(n)].map((_, i) => new Date(a.getFullYear(), a.getMonth(), i + 1)); list = dates.map(d => day(D.backOf(d))); prev = add([...Array(pn)].map((_, i) => day(D.backOf(new Date(a.getFullYear(), a.getMonth() - 1, i + 1)))));
        labs = dates.map(d => d.getDate()); ttl = D.monthYear(a); every = 5;
      } else {
        const y = TODAY.getFullYear() + o, sumM = (yy, mm) => { let t = { m: 0, w: 0 }; for (let i = new Date(yy, mm + 1, 0).getDate(); i; i--) t = add([t, day(D.backOf(new Date(yy, mm, i)))]); return t; };
        dates = [...Array(12)].map((_, i) => new Date(y, i, 1)); list = dates.map((_, i) => sumM(y, i)); prev = add(dates.map((_, i) => sumM(y - 1, i))); labs = dates.map(d => D.mon(d)[0]); ttl = String(y);
      }
      const t = add(list), ch = total(prev) ? Math.round((total(t) - total(prev)) / total(prev) * 100) : null;
      const more = D.dayAt(D.DAYS - 1) < dates[0];
      const x = list[s], h = s == null ? big(total(t)) + cap(`Mobile ${bytes(t.m)} · Wi-Fi ${bytes(t.w)}${ch == null ? '' : `&ensp;·&ensp;${ch >= 0 ? '▲' : '▼'} ${Math.abs(ch)}%`}`)
        : head(m === 2 ? D.monthYear(dates[s]) : D.date(dates[s]), m === 2 ? 'Open month' : 'Open day', m === 2 ? `month:${s}` : `day:${D.backOf(dates[s])}`) + big(total(x)) + cap(`Mobile ${bytes(x.m)} · Wi-Fi ${bytes(x.w)}`);
      const all = [...Array(D.DAYS)].map((_, b) => total(day(b))), at = all.indexOf(Math.max(...all)), sumAll = all.reduce((a, b) => a + b);
      const first = D.dayAt(D.DAYS - 1);
      return title('History', 'Every byte, kept') + seg('mode', ['Week', 'Month', 'Year'], m)
        + card(`<div class="pg">${btn('prev', ic('chevron_left', 15), 'round s' + (more ? '' : ' no'), 'Previous')}<span class="sub">${ttl}</span>${btn('next', ic('chevron_right', 15), 'round s' + (o < 0 ? '' : ' no'), 'Next')}</div><div class="hh">${h}</div>` + bars('hist', list, Object.assign(labs, { full: i => m === 2 ? D.monthYear(dates[i]) : D.date(dates[i]) }), { sel: s, every, h: 170 }) + legend, 'p18')
        + card(head('Last 6 months', 'Tap a day') + heat() + `<div class="labs2"><span>${D.mon(D.dayAt(182))}</span><i></i>Less<b>More</b></div>`, 'p18')
        + grid([['All-time total', bytes(sumAll)], ['Daily average', bytes(sumAll / D.DAYS)], ['Busiest day', bytes(all[at])], ['On', D.date(D.dayAt(at))], ['History since', D.date(first)], ['Active streak', `${D.DAYS} days`]])
        + `<p class="cap mid">Flux saves your usage every hour on this phone, so history keeps growing even after Android forgets it.</p>`;
    },
    () => { // Apps
      const n = [1, 7, 30, D.DAYS][st.range], net = ['all', 'm', 'w'][st.net], list = apps(n, net), t = list.reduce((a, x) => a + x.t, 0), bg = list.reduce((a, x) => a + x.bg, 0);
      return title('Apps', 'Who used your data') + seg('range', ['Today', '7 days', '30 days', 'All time'], st.range)
        + `<div class="chips">${['All networks', 'Mobile data', 'Wi-Fi'].map((l, i) => btn('net:' + i, l, 'chip' + (i === st.net ? ' on' : ''))).join('')}</div>`
        + `<div class="sum"><div>${cap(`${list.length} apps`)}${big(t)}</div><div>${cap('Background')}<p class="gv">${Math.round(bg / t * 100)}%</p></div></div>`
        + list.map(a => card(appRow(a, bytes(a.t), a.t / list[0].t, `↓ ${bytes(a.rx)}&ensp;↑ ${bytes(a.tx)}${net === 'all' && a.m && a.w ? `&ensp;·&ensp;${Math.round(a.m / a.t * 100)}% mobile` : ''}&ensp;·&ensp;${Math.round(APPS[a.i].bg * 100)}% background`, st.net === 2 ? 'var(--wifi)' : undefined), 'tight')).join('');
    },
    () => { // Insights
      const back = (TODAY.getDay() + 6) % 7, wk = [...Array(back + 1)].map((_, b) => day(b)), lw = [...Array(back + 1)].map((_, b) => day(b + 7)), t = total(add(wk)), l = total(add(lw)), ch = Math.round((t - l) / l * 100);
      const best = wk.reduce((a, x, b) => total(x) > total(wk[a]) ? b : a, 0), top = apps(back + 1)[0];
      const rh = Array.from({ length: 24 }, () => ({ m: 0, w: 0 })); for (let b = 0; b < 30; b++) hours(b).forEach((x, h) => { rh[h].m += x.m; rh[h].w += x.w; });
      const rt = total(add(rh)), pk = rh.reduce((a, x, h) => total(x) > total(rh[a]) ? h : a, 0), night = [23, 0, 1, 2, 3, 4, 5].reduce((a, h) => a + total(rh[h]), 0);
      const mon = add([...Array(30)].map((_, b) => day(b))), bgl = apps(7).sort((a, b) => b.bg - a.bg).slice(0, 5);
      const nets = [['Home', .71, 30], ['Office', .19, 21], ['Café', .06, 7], ['Hotel', .04, 2]], line = (a, b) => `<p class="ln"><span class="cap">${a}</span><span>${b}</span></p>`;
      const p = st.plan, gb = p.type === 1 ? p.quota / 1024 * p.valid : p.quota / 1024;
      return title('Insights', 'Patterns in your data')
        + card(`<p class="lab">THIS WEEK</p>${big(t)}${cap(`${Math.abs(ch)}% ${ch >= 0 ? 'more' : 'less'} than the same days last week`)}<div style="height:12px"></div>` + line('Top app', `${APPS[top.i].name} · ${bytes(top.t)}`) + line('Busiest day', `${D.wd(D.dayAt(best))} · ${bytes(total(wk[best]))}`) + line('Daily average', bytes(t / (back + 1))) + line('Late night (11 PM – 6 AM)', `${Math.round(night / rt * 100)}% of the last 30 days`), 'recap')
        + card(head('Your daily rhythm', '30 days') + cap(`You use the most data around ${HL[pk]}.`) + '<div style="height:12px"></div>' + bars('rh', rh, HL, { every: 6, h: 120, tap: false }) + legend, 'p18')
        + card(head('Background data', '7 days') + cap("Apps using data while you're not looking at them.") + bgl.map(a => appRow(a, bytes(a.bg), a.bg / bgl[0].bg, `${Math.round(APPS[a.i].bg * 100)}% of its ${bytes(a.t)} was in the background`, 'var(--amb)')).join(''), 'p18')
        + (st.set.wifi ? card(head('Wi-Fi networks', '30 days') + '<div style="height:8px"></div>' + nets.map(([n, f, d]) => `<div class="wn"><p class="n"><b>${n}</b><span>${bytes(mon.w * f)}</span></p>${share(f / .71, 'var(--wifi)')}${cap(`Used on ${d} days`)}</div>`).join(''), 'p18', 'data-at="wifi"') : `<div data-at="wifi">${banner('wifi', 'wifi', 'Wi-Fi by network', 'See how much you use at home, work or on a hotspot. Needs location permission.', 'Turn on')}</div>`)
        + grid([['Last 30 days', bytes(total(mon))], ['Per day', bytes(total(mon) / 30)], ['On mobile data', `${Math.round(mon.m / total(mon) * 100)}%`], ['On Wi-Fi', `${100 - Math.round(mon.m / total(mon) * 100)}%`], ['Plan cost per GB', p.type && p.price ? `₹${(p.price / gb).toFixed(1)}` : 'Add price'], ['Apps seen', APPS.length]]);
    },
  ];
  const title = (t, s, r = '') => `<div class="title"><div><p class="lab">${s.toUpperCase()}</p><h3>${t}</h3></div>${r}</div>`;
  const heat = () => {
    const endBack = -(7 - (TODAY.getDay() || 7)), n = 26 * 7, v = [...Array(n)].map((_, i) => endBack + n - 1 - i), max = Math.max(...v.map(b => b < 0 ? 0 : total(day(b))));
    return `<div class="heat">${v.map(b => b < 0 ? '<i></i>' : `<button type="button" data-act="day:${b}" tabindex="-1" aria-label="${D.date(D.dayAt(b))}" style="opacity:${(.22 + .78 * total(day(b)) / max).toFixed(2)}"></button>`).join('')}</div>`;
  };
  const sheetTop = (t, s = '', lead = '') => `<div class="stop">${btn('back', ic('chevron_left', 18), 'round', 'Back')}${lead}<div>${s ? cap(s) : ''}<h4>${t}</h4></div></div>`;
  const stepper = (act, v) => `<div class="step">${btn(act + ':-1', '−', '', 'Less')}<span class="ttl">${v}</span>${btn(act + ':1', '+', '', 'More')}</div>`;
  const chips = (act, l, on) => `<div class="chips in">${l.map(([v, t]) => btn(`${act}:${v}`, t, 'chip' + (v === on ? ' on' : ''))).join('')}</div>`;

  const sheets = {
    app: i => {
      const n = [7, 30, 90][st.span], s = st.sel.app, a = APPS[i], list = [...Array(n)].map((_, k) => ({ m: D.HISTORY[n - 1 - k].m[i], w: D.HISTORY[n - 1 - k].w[i] })), t = add(list), T = total(t);
      const rh = Array.from({ length: 24 }, () => ({ m: 0, w: 0 })); for (let b = 0; b < n; b++) D.hoursOf(b, i).forEach((x, h) => { rh[h].m += x.m; rh[h].w += x.w; });
      const pk = rh.reduce((q, x, h) => total(x) > total(rh[q]) ? h : q, 0), life = D.appsOver(D.DAYS).find(x => x.i === i).t;
      const dt = s != null && D.dayAt(n - 1 - s);
      return sheetTop(a.name, a.pkg, appIcon(a, 44)) + seg('span', ['7 days', '30 days', '90 days'], st.span)
        + card((s == null ? big(T) + cap(`in the last ${n} days`) : big(total(list[s])) + cap(`${D.date(dt)} · Mobile ${bytes(list[s].m)} · Wi-Fi ${bytes(list[s].w)}`)) + '<div style="height:14px"></div>' + bars('app', list, Object.assign(n === 7 ? list.map((_, k) => D.wd(D.dayAt(n - 1 - k)).slice(0, 2)) : [], { full: k => D.date(D.dayAt(n - 1 - k)) }), { sel: s, h: 140 }) + legend, 'p18')
        + grid([['Downloaded', bytes(T * (1 - a.up))], ['Uploaded', bytes(T * a.up)], ['In foreground', bytes(T * (1 - a.bg))], ['In background', bytes(T * a.bg)], ['Mobile data', bytes(t.m)], ['Wi-Fi', bytes(t.w)], ['Peak day', bytes(Math.max(...list.map(total)))], ['Most active', `${HL[pk]} – ${HL[(pk + 1) % 24]}`], ['All time', bytes(life)], ['Daily average', bytes(T / n)]])
        + card(head('Time of day', `last ${n} days`) + '<div style="height:12px"></div>' + bars('x', rh, HL, { every: 6, h: 110, tap: false }), 'p18')
        + card(swRow('out:' + i, 'Leave out of totals', 'Hide this app from Today, History, widgets and alerts', st.out.has(i)), 'list');
    },
    day: b => {
      const d = D.dayAt(b), t = day(b), h = hours(b), s = st.sel.day, list = apps(1, 'all', b), sum = f => list.reduce((a, x) => a + f(x), 0);
      return sheetTop(D.date(d), D.monthYear(d)) + grid([['Total', bytes(total(t))], ['Background', bytes(sum(x => x.bg))], ['Mobile data', bytes(t.m)], ['Wi-Fi', bytes(t.w)], ['Downloaded', bytes(sum(x => x.rx))], ['Uploaded', bytes(sum(x => x.tx))]])
        + card((s != null ? head(`${HL[s]} – ${HL[(s + 1) % 24]}`, bytes(total(h[s]))) : head('Hour by hour')) + '<div style="height:12px"></div>' + (b < 90 ? bars('day', h, HL, { sel: s, every: 6, h: 130 }) : cap("Hourly detail isn't available for this day — it was saved as a daily total (from before Flux was installed, or older than 90 days).")), 'p18')
        + card(head('Apps', String(list.length)) + list.map(a => appRow(a, bytes(a.t), a.t / list[0].t, `Mobile ${bytes(a.m)} · Wi-Fi ${bytes(a.w)}`)).join(''), 'p18');
    },
    live: () => {
      const t = test, run = t.ph > 0 && t.ph < 4, v = t.ph === 4 ? t.down : t.ph > 1 ? t.now : 0;
      return sheetTop('Live', 'Wi-Fi')
        + card(`<div class="nets nb"><div><p class="lab" style="color:var(--acc)">DOWNLOAD</p><p class="lv ld2"></p></div><div><p class="lab" style="color:var(--wifi)">UPLOAD</p><p class="lv lu2"></p></div></div><svg class="lg" viewBox="0 0 332 140" preserveAspectRatio="none"><defs><linearGradient id="lgf" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="var(--acc)" stop-opacity=".28"/><stop offset="1" stop-color="var(--acc)" stop-opacity="0"/></linearGradient></defs><path class="fa" fill="url(#lgf)"/><path class="up" fill="none" stroke="var(--wifi)"/><path class="dn" fill="none" stroke="var(--acc)"/></svg><div class="leg"><i style="background:var(--acc)"></i>Download<i style="background:var(--wifi)"></i>Upload<em>last 90 s</em></div>`)
        + card(`${head('Speed test', ['Ready', 'Ping', 'Download', 'Upload', 'Done'][t.ph])}<div class="gauge"><svg viewBox="0 0 220 220"><path d="${arc(1)}" class="tr"/><path d="${arc(1)}" class="fl" pathLength="100" style="stroke:var(--${t.ph === 3 ? 'wifi' : 'acc'});stroke-dasharray:${gf(v)} 200;opacity:${v ? 1 : 0}"/>${[0, 1, 2, 3].map(k => { const a = (135 + 90 * k) * Math.PI / 180; return `<line x1="${110 + 76 * Math.cos(a)}" y1="${110 + 76 * Math.sin(a)}" x2="${110 + 68 * Math.cos(a)}" y2="${110 + 68 * Math.sin(a)}"/>`; }).join('')}</svg><div><span class="bigv gnum">${fm(v)}</span><span class="sub">Mbps</span></div></div>
          <div class="res"><div>${cap('Ping')}<p class="rp">${t.ping ? t.ping + ' ms' : '—'}</p></div><div>${cap('Download')}<p class="rd">${t.down ? fm(t.down) + ' Mbps' : '—'}</p></div><div>${cap('Upload')}<p class="ru">${t.up ? fm(t.up) + ' Mbps' : '—'}</p></div></div>${btn('test', run ? 'Stop' : t.ph === 4 ? 'Test again' : 'Start test', 'pbtn' + (run ? ' q' : ''))}<p class="cap mid" style="padding:10px 0 0">Uses about 20–80 MB, depending on your speed.</p>`, '', 'data-at="test"')
        + label('PAST TESTS') + card(past.map(r => `<div class="row"><div><b>${r[0]}</b>${cap(r[1])}</div><div class="r"><span class="sub hi">↓ ${fm(r[2])}&ensp;↑ ${fm(r[3])}</span>${cap(r[4] + ' ms ping')}</div></div>`).join(''), 'list');
    },
    plan: () => {
      const p = st.plan, gb = p.type === 1 ? p.quota / 1024 * p.valid : p.quota / 1024;
      return sheetTop('Data plan', 'Quota, reset time and recharge')
        + card(`<b>How is your plan counted?</b><div style="height:10px"></div>${seg('ptype', ['No plan', 'Daily', 'Monthly'], p.type)}<div style="height:8px"></div>${cap(["Flux still records everything — you just won't get a quota ring or alerts.", 'A fresh quota every day, like 1.5 GB/day or 2 GB/day packs.', 'One allowance for the whole billing cycle.'][p.type])}`, 'p18')
        + (p.type ? card(`<b>${p.type === 1 ? 'Data per day' : 'Data per cycle'}</b>${stepper('quota', bytes(p.quota * MB))}${chips('q', (p.type === 1 ? [1024, 1536, 2048, 3072, 5120, 6144] : [10240, 25600, 51200, 102400]).map(v => [v, bytes(v * MB)]), p.quota)}`, 'p18')
          + card(p.type === 1 ? `<b>Quota resets at</b>${stepper('reset', clock(p.reset))}` : `<b>Cycle starts on day</b>${stepper('cycle', p.cycle)}`, 'p18')
          + label('RECHARGE (OPTIONAL)') + card(`<b>Pack started</b>${stepper('start', D.date(D.dayAt(p.start)))}<b>Valid for</b>${chips('valid', [1, 7, 28, 30, 56, 84, 365].map(v => [v, `${v} day${v > 1 ? 's' : ''}`]), p.valid)}<b style="display:block;margin-top:16px">Price paid</b><div class="price">₹<span>${p.price}</span></div>${cap(`Pack ends ${D.date(D.dayAt(p.start - p.valid))}. Flux reminds you a day before.`)}${cap(`That's about ₹${(p.price / gb).toFixed(1)} per GB.`)}`, 'p18') : '');
    },
    out: () => sheetTop('Left-out apps', `${st.out.size} hidden from totals`) + cap('Left-out apps are still recorded, just not counted in Today, History, widgets or plan alerts.') + APPS.map((a, i) => card(`<div class="row">${appIcon(a, 36)}<div><p>${a.name}</p>${cap(a.pkg)}</div>${sw('out:' + i, st.out.has(i), a.name)}</div>`, 'list')).join(''),
    settings: () => {
      const s = st.set, p = st.plan;
      return sheetTop('Settings') + label('APPEARANCE')
        + card(`<b>Theme</b><div style="height:10px"></div>${seg('theme', ['System', 'Light', 'Dark'], st.theme)}<div style="height:20px"></div><b>Accent color</b>${cap(ACC[st.accent][0])}<div class="acc">${ACC.map((a, i) => btn('acc:' + i, `<i style="background:${st.theme === 1 ? a[2] : a[1]}"></i>`, i === st.accent ? 'on' : '', a[0])).join('')}</div>`, 'p18')
        + card(swRow('set:haptics', 'Haptics', 'Crisp taps on buttons, switches and charts', s.haptics), 'list')
        + label('STATUS BAR & NOTIFICATION') + card(swRow('set:live', 'Live speed in status bar', 'Shows the current speed as the notification icon', s.live) + swRow('set:notif', "Today's usage in notification", 'Mobile and Wi-Fi totals for today', s.notif) + swRow('set:lock', 'Show on lock screen', '', s.lock), 'list')
        + label('DATA PLAN & ALERTS') + card(actRow('plan', 'Data plan', p.type ? `${bytes(p.quota * MB)} per ${p.type === 1 ? 'day' : 'month'}` : 'Not set') + swRow('set:warn', 'Warn me early', `When I've used ${st.warnAt}% of my quota`, s.warn)
          + `<div class="slide${s.warn ? '' : ' dim'}"><p><span>Warning level</span><span class="sub">${st.warnAt}%</span></p><input type="range" min="50" max="95" step="5" value="${st.warnAt}" aria-label="Warning level" style="--v:${(st.warnAt - 50) / 45}" ${s.warn ? '' : 'disabled'}></div>` + swRow('set:limit', 'Limit reached', 'When the whole quota is used', s.limit) + swRow('set:rech', 'Recharge reminder', 'A day before your pack ends', s.rech), 'list')
        + label('TRACKING') + card(swRow('set:wifi', 'Wi-Fi network names', 'Split Wi-Fi usage by network. Needs location permission; nothing leaves your phone.', s.wifi) + actRow('outs', 'Left-out apps', st.out.size ? `${st.out.size} hidden from totals` : 'None'), 'list')
        + `<div data-at="backup">${label('BACKUP & RESTORE')}</div>` + card(actRow('nop', 'Change backup file', 'Pick Drive (or any folder) in the file picker') + swRow('set:auto', 'Daily auto-backup', `Last backup ${st.backed}`, s.auto) + actRow('backup', 'Back up now') + actRow('nop', 'Restore from backup', 'Brings back all history from a Flux backup file') + actRow('nop', 'Export as spreadsheet (CSV)', 'Every app, every day'), 'list')
        + (st.msg ? `<p class="cap" style="color:var(--acc);padding:0 8px" role="status">${st.msg}</p>` : '');
    },
  };

  // ---- Speed test and live speed (made up) ----
  const fm = v => v >= 100 ? v.toFixed(0) : v.toFixed(1), gf = v => Math.min(1, Math.log10(v + 1) / 3) * 100;
  const arc = () => { const p = a => [110 + 94 * Math.cos(a * Math.PI / 180), 110 + 94 * Math.sin(a * Math.PI / 180)]; return `M${p(135)}A94 94 0 1 1 ${p(45)}`; };
  const past = [['Wi-Fi · Home', 'Yesterday, 8:15 PM', 212, 88.400, 9], ['Mobile data', 'Yesterday, 1:02 PM', 146, 31.200, 24], ['Wi-Fi · Office', 'Monday, 10:48 AM', 93.500, 90.100, 6]];
  let test = { ph: 0, now: 0, ping: 0, down: 0, up: 0 }, timer = 0;
  const live = Array.from({ length: 90 }, (_, i) => [1.6 + Math.sin(i / 9) * .8 + Math.sin(i / 2.300) * .35, .22 + Math.sin(i / 5) * .1]);
  function drawLive() {
    const [d, u] = live[89], t = ([v, x]) => `${v} ${x}`, sd = D.speed(d * MB), su = D.speed(u * MB), put = (q, h) => el.querySelectorAll(q).forEach(e => { e.innerHTML = h; });
    put('.ld', '↓ ' + t(sd)); put('.lu', '↑ ' + t(su)); put('.ld2', `<span class="bigv">${sd[0]}</span><span class="sub">${sd[1]}</span>`); put('.lu2', `<span class="bigv">${su[0]}</span><span class="sub">${su[1]}</span>`);
    $('.spd').innerHTML = st.set.live ? `<b>${D.speed((d + u) * MB)[0]}</b>${D.speed((d + u) * MB)[1]}` : '';
    const g = over.querySelector('.lg'); if (!g) return;
    const top = Math.max(...live.flat()) * 1.15, path = k => live.map((x, i) => `${i ? 'L' : 'M'}${(i * 332 / 89).toFixed(1)} ${(140 - x[k] / top * 138).toFixed(1)}`).join('');
    g.querySelector('.dn').setAttribute('d', path(0)); g.querySelector('.up').setAttribute('d', path(1)); g.querySelector('.fa').setAttribute('d', path(0) + 'L332 140L0 140Z');
  }
  function runTest() {
    clearInterval(timer);
    if (test.ph > 0 && test.ph < 4) { test = { ph: 0, now: 0, ping: 0, down: 0, up: 0 }; return draw(); }
    test = { ph: 1, now: 0, ping: 0, down: 0, up: 0 }; draw(); let n = 0;
    timer = setInterval(() => {
      n++;
      const at = n - 8, ease = x => 1 - Math.exp(-x / 6), was = test.ph;
      if (n === 8) { test.ph = 2; test.ping = 9; } else if (n === 40) { test.ph = 3; test.down = 218; test.now = 0; } else if (n === 66) { test.ph = 4; test.up = 91.600; clearInterval(timer); past.unshift(['Wi-Fi · Home', 'Just now', 218, 91.600, 9]); past.length = 4; }
      if (test.ph === 2) test.now = 218 * ease(at) * (1 + Math.sin(n) * .04); if (test.ph === 3) test.now = 91.600 * ease(n - 40) * (1 + Math.sin(n) * .04);
      if (was !== test.ph) return draw();
      const f = over.querySelector('.fl'); if (f && test.ph > 1) { f.style.strokeDasharray = `${gf(test.now)} 200`; f.style.opacity = 1; over.querySelector('.gnum').textContent = fm(test.now); }
    }, 110);
  }

  // ---- Home screen with Flux's widgets ----
  const drawHome = () => {
    const t = day(0), p = planOf(), wk = [6, 5, 4, 3, 2, 1, 0].map(b => total(day(b))), mx = Math.max(...wk), top = apps(1).slice(0, 3), [v, u] = D.split2(total(t));
    const left = p ? `${bytes(Math.max(0, p.quota - p.used))} left` : 'No plan set', r = (s, w) => p ? ring(Math.min(1, p.frac), 0, s, w) : ring(t.m / total(t), t.w / total(t), s, w);
    home.innerHTML = `<div class="w big">${r(82, 9)}<div><p class="wl">FLUX · TODAY</p><p class="wv">${v}<small>${u}</small></p><div class="wn2"><span><i style="color:var(--acc)">Mobile</i>${bytes(t.m)}</span><span><i style="color:var(--wifi)">Wi-Fi</i>${bytes(t.w)}</span></div><p class="ws">${left}</p></div>
      <div class="wb"><p class="wl g">LAST 7 DAYS</p><div class="wbars">${wk.map((x, i) => `<i style="height:${Math.max(5, x / mx * 100)}%;opacity:${i === 6 ? 1 : .53}"></i>`).join('')}</div><div class="wd">${[6, 5, 4, 3, 2, 1, 0].map(b => `<span>${D.wd(D.dayAt(b))[0]}</span>`).join('')}</div>${top.map(a => `<p class="wa">${appIcon(APPS[a.i], 20)}<b>${APPS[a.i].name}</b><span>${bytes(a.t)}</span></p>`).join('')}</div></div>
      <div class="two"><div class="w">${r(40, 5)}<b style="flex:1"></b><p class="wl">TODAY</p><p class="wv">${v}<small>${u}</small></p><p class="ws">${left}</p></div><div class="w"><p class="wl g">WI-FI</p><b style="flex:1"></b><p class="wv s ld3"></p><p class="wv s lu3"></p></div></div>
      <div class="dock">${[0, 2, 5].map(i => `<span>${appIcon(APPS[i], 56)}</span>`).join('')}<button type="button" data-act="open" aria-label="Open Flux" class="fx">${ic('flux', 32)}</button></div>`;
    const a = (c, k, x) => { const [q, z] = D.speed(live[89][k] * MB); return `<i style="color:var(--${c})">${x}</i> ${q}<small>${z}</small>`; };
    home.querySelector('.ld3').innerHTML = a('acc', 0, '↓'); home.querySelector('.lu3').innerHTML = a('wifi', 1, '↑');
  };

  // ---- Drawing and input ----
  function draw(keep = true) {
    const y = page.scrollTop, top = st.stack[st.stack.length - 1];
    page.innerHTML = tab[st.tab]();
    page.scrollTop = keep ? y : 0;
    tabs.innerHTML = `<div class="bar" style="--p:${st.tab}"><i></i>${[['Today', 'today'], ['History', 'history'], ['Apps', 'apps'], ['Insights', 'insights']].map(([l, i], n) => btn('tab:' + n, ic(i, 22) + `<span>${l}</span>`, n === st.tab ? 'on' : '')).join('')}</div>${btn('live', ic('speed', 24), 'side', 'Live speed')}`;
    const oy = over.scrollTop;
    if (top) { over.innerHTML = sheets[top[0]](top[1]); over.scrollTop = keep ? oy : 0; }
    over.classList.toggle('in', !!top); page.inert = tabs.inert = !!top || st.home; over.inert = !top || st.home;
    home.classList.toggle('in', st.home); home.inert = !st.home; if (st.home) drawHome();
    const light = st.theme === 1, a = ACC[st.accent], w = ['Flux', 'Ice', 'Violet'].includes(a[0]) ? ['#30d158', '#1fa347'] : ['#64d2ff', '#0a95c8'];
    screen.dataset.theme = light && !st.home ? 'light' : 'dark';
    screen.style.setProperty('--acc', a[light ? 2 : 1]); screen.style.setProperty('--wifi', w[light ? 1 : 0]);
    screen.style.setProperty('--on', ['Solar', 'Titanium', 'Ice'].includes(a[0]) && !light ? '#0b0b0f' : '#fff');
    drawLive();
  }
  const push = (n, v) => { const top = st.stack[st.stack.length - 1]; if (top && top[0] === n) return; st.stack.push([n, v]); st.sel.app = st.sel.day = undefined; draw(); over.scrollTop = 0; };
  const pick = (k, v) => { st[k] = v; st.sel = {}; draw(); };
  const clamp = (v, a, b) => Math.max(a, Math.min(b, v));
  const act = {
    tab: v => { if (+v !== st.tab) { st.tab = +v; st.sel = {}; draw(false); } }, back: () => { st.stack.pop(); st.msg = ''; draw(); }, open: () => { st.home = false; draw(); },
    settings: () => push('settings'), plan: () => push('plan'), live: () => push('live'), outs: () => push('out'), app: v => push('app', +v), day: v => push('day', +v),
    bar: (id, i) => { st.sel[id] = st.sel[id] === +i ? undefined : +i; draw(); },
    mode: v => { st.off = 0; pick('mode', +v); }, prev: () => { if (!$('.pg .no') || st.off === 0) pick('off', st.off - 1); }, next: () => { if (st.off < 0) pick('off', st.off + 1); },
    month: i => { const y = TODAY.getFullYear() + st.off; st.off = (y - TODAY.getFullYear()) * 12 + +i - TODAY.getMonth(); pick('mode', 1); },
    range: v => pick('range', +v), net: v => pick('net', +v), span: v => pick('span', +v), theme: v => pick('theme', +v), acc: v => pick('accent', +v),
    out: v => { st.out.has(+v) ? st.out.delete(+v) : st.out.add(+v); draw(); }, set: k => { st.set[k] = !st.set[k]; draw(); }, wifi: () => { st.set.wifi = 1; draw(); },
    ptype: v => { const p = st.plan; p.type = +v; if (+v === 1 && p.quota > 10240) p.quota = 6144; if (+v === 2 && p.quota < 10240) p.quota = 102400; draw(); },
    quota: v => { const p = st.plan; p.quota = clamp(p.quota + v * (p.type === 2 ? 1024 : 256), 256, 1048576); draw(); }, q: v => { st.plan.quota = +v; draw(); },
    reset: v => { st.plan.reset = (st.plan.reset + v * 30 + 1440) % 1440; draw(); }, cycle: v => { st.plan.cycle = (st.plan.cycle - 1 + +v + 31) % 31 + 1; draw(); },
    start: v => { st.plan.start = clamp(st.plan.start - v, 0, 400); draw(); }, valid: v => { st.plan.valid = +v; draw(); },
    test: runTest, backup: () => { st.backed = 'just now'; st.msg = 'Backed up (3.1 MB).'; draw(); }, nop: () => {},
  };
  el.addEventListener('click', e => {
    const b = e.target.closest('[data-act]'); if (!b) return;
    const [k, ...v] = b.dataset.act.split(':'), id = b.dataset.act; act[k](...v);
    const again = el.querySelector(`[data-act="${CSS.escape(id)}"]`); if (again && document.activeElement !== again && !again.closest('[inert]')) again.focus({ preventScroll: true });
  });
  el.addEventListener('input', e => { if (e.target.type === 'range') { st.warnAt = +e.target.value; e.target.style.setProperty('--v', (st.warnAt - 50) / 45); e.target.previousElementSibling.lastElementChild.textContent = st.warnAt + '%'; } });
  el.addEventListener('change', e => { if (e.target.type === 'range') draw(); });

  let clockTimer = 0, k = 90, on = 1;
  const tick = () => { k++; live.shift(); live.push([1.6 + Math.sin(k / 9) * .8 + Math.sin(k / 2.300) * .35 + Math.random() * .2, .22 + Math.sin(k / 5) * .1 + Math.random() * .04]); drawLive(); if (st.home) drawHome(); };
  const phone = {
    el, state: st,
    /** Shows one feature, by id from FEATURES. */
    go(id) {
      const t = ['today', 'history', 'apps', 'insights'].indexOf(id);
      if (id !== 'test' && test.ph) { clearInterval(timer); test = { ph: 0, now: 0, ping: 0, down: 0, up: 0 }; }
      st.stack = []; st.sel = {}; st.msg = ''; st.home = id === 'widgets';
      if (t >= 0) st.tab = t; if (id === 'wifi') { st.tab = 3; st.set.wifi = 1; }
      if (id === 'plan') st.stack = [['plan']]; if (id === 'live' || id === 'test') st.stack = [['live']]; if (id === 'backup') st.stack = [['settings']];
      draw(false);
      const at = el.querySelector(`[data-at="${id}"]`); if (at) { const box = at.closest('.page,.over'); box.scrollTop = at.offsetTop - 64; }
      if (id === 'test') runTest();
    },
    /** Screen brightness, 0 (off) to 1. The live numbers only run while it is on. */
    light(v) { if (v === on) return; on = v; $('.off').style.opacity = 1 - v; const run = v > .5; if (run && !clockTimer) clockTimer = setInterval(tick, 1000); if (!run && clockTimer) { clearInterval(clockTimer); clockTimer = 0; } },
  };
  draw(false); on = -1; phone.light(1);
  return phone;
}
