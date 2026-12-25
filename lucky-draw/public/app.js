'use strict';
// แอปจับสลากงานปาร์ตี้ — ข้อมูลทั้งหมดเก็บใน localStorage ของเบราว์เซอร์เครื่องที่ใช้งาน
const KEY = 'party-lucky-draw-v1';
const CATS = { grand: 'รางวัลใหญ่', wheel: 'กงล้อ', game: 'เกม' };
const blank = () => ({
  title: 'งานปาร์ตี้ปีใหม่บริษัท', employees: [], prizes: [], winners: [], plays: [],
  settings: { noRepeat: true, countAll: false, sound: true, gameOnce: true, winBoxes: 3 },
});
let S = load();
const ui = { tab: 'grand', busy: false, grandPrize: null, grandCount: 1, lastDraw: [], wheelMode: 'prize',
  wheelPrize: '', wheelSpinner: '', rot: 0, game: { step: 'name' }, empSearch: '', resFilter: '' };

function load() {
  try {
    const d = JSON.parse(localStorage.getItem(KEY));
    if (d && Array.isArray(d.employees)) return { ...blank(), ...d, settings: { ...blank().settings, ...d.settings } };
  } catch (e) { /* ข้อมูลเสีย เริ่มใหม่ */ }
  return blank();
}
const save = () => localStorage.setItem(KEY, JSON.stringify(S));
const $ = (s, el = document) => el.querySelector(s);
const esc = s => String(s ?? '').replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
const uid = () => (crypto.randomUUID ? crypto.randomUUID() : Date.now().toString(36) + Math.random().toString(36).slice(2));
const sleep = ms => new Promise(r => setTimeout(r, ms));

// สุ่มแบบไม่ลำเอียงด้วย crypto
function randInt(n) {
  const max = Math.floor(0x100000000 / n) * n, a = new Uint32Array(1);
  do crypto.getRandomValues(a); while (a[0] >= max);
  return a[0] % n;
}
const pick = arr => arr[randInt(arr.length)];
function shuffle(arr) {
  const a = arr.slice();
  for (let i = a.length - 1; i > 0; i--) { const j = randInt(i + 1); [a[i], a[j]] = [a[j], a[i]]; }
  return a;
}

// ---------- ข้อมูล ----------
const emp = id => S.employees.find(e => e.id === id);
const prize = id => S.prizes.find(p => p.id === id);
const used = p => S.winners.filter(w => w.prizeId === p.id).length;
const left = p => (p.blank ? Infinity : Math.max(0, p.qty - used(p)));
const prizesOf = cat => S.prizes.filter(p => p.cat === cat);
function eligible(mode) {
  return S.employees.filter(e => !e.out && !(S.settings.noRepeat &&
    S.winners.some(w => w.empId === e.id && (S.settings.countAll || w.mode === mode))));
}
function addWinner(e, p, mode) {
  const w = { id: uid(), empId: e ? e.id : null, empName: e ? e.name : '(ไม่ระบุชื่อ)', dept: e ? e.dept : '',
    prizeId: p ? p.id : null, prizeName: p ? p.name : 'ผู้ชนะ', giver: p ? p.giver : '', mode, time: Date.now() };
  S.winners.push(w); save();
  return w;
}

// ---------- เสียง / พลุกระดาษ ----------
let actx;
function beep(freq = 880, dur = 0.05, vol = 0.08) {
  if (!S.settings.sound) return;
  try {
    actx = actx || new (window.AudioContext || window.webkitAudioContext)();
    const o = actx.createOscillator(), g = actx.createGain();
    o.frequency.value = freq; o.type = 'triangle'; g.gain.value = vol;
    g.gain.exponentialRampToValueAtTime(0.0001, actx.currentTime + dur);
    o.connect(g).connect(actx.destination); o.start(); o.stop(actx.currentTime + dur);
  } catch (e) { /* ไม่มีเสียงก็ไม่เป็นไร */ }
}
const fanfare = () => [523, 659, 784, 1047].forEach((f, i) => setTimeout(() => beep(f, 0.35, 0.12), i * 130));
const sad = () => [392, 330, 262].forEach((f, i) => setTimeout(() => beep(f, 0.3, 0.1), i * 180));
function confetti() {
  const c = $('#confetti'), x = c.getContext('2d');
  c.width = innerWidth; c.height = innerHeight;
  const cols = ['#ffd35c', '#ff5d73', '#3ddc97', '#5cc8ff', '#c77dff', '#ffffff'];
  const P = Array.from({ length: 180 }, () => ({ x: Math.random() * c.width, y: -20 - Math.random() * c.height * 0.5,
    vx: (Math.random() - 0.5) * 6, vy: 3 + Math.random() * 5, s: 6 + Math.random() * 8, r: Math.random() * 6, c: pick(cols) }));
  const t0 = performance.now();
  (function frame(t) {
    x.clearRect(0, 0, c.width, c.height);
    if (t - t0 > 4500) return;
    for (const p of P) {
      p.x += p.vx; p.y += p.vy; p.r += 0.15;
      x.save(); x.translate(p.x, p.y); x.rotate(p.r); x.fillStyle = p.c; x.fillRect(-p.s / 2, -p.s / 4, p.s, p.s / 2); x.restore();
    }
    requestAnimationFrame(frame);
  })(t0);
}
function modal({ emoji, title, text, win }) {
  return new Promise(res => {
    $('#modal-box').innerHTML = `<div class="emoji">${emoji}</div><h2>${esc(title)}</h2><p>${text || ''}</p><button class="primary" id="m-ok">ตกลง</button>`;
    $('#modal').hidden = false;
    if (win) { confetti(); fanfare(); } else if (win === false) sad();
    $('#m-ok').onclick = () => { $('#modal').hidden = true; res(); };
    $('#m-ok').focus();
  });
}

// ---------- โครงหน้า ----------
function render() {
  $('#title').textContent = '🎉 ' + S.title;
  document.title = S.title + ' — จับสลาก';
  document.querySelectorAll('#tabs button').forEach(b => b.classList.toggle('on', b.dataset.tab === ui.tab));
  ({ grand: viewGrand, wheel: viewWheel, game: viewGame, results: viewResults, admin: viewAdmin })[ui.tab]();
}
const emptyMsg = t => `<div class="empty">${t}<br><br><button data-act="tab" data-tab="admin">⚙️ ไปหน้าจัดการ</button></div>`;

// ---------- 1) รางวัลใหญ่ ----------
function viewGrand() {
  const ps = prizesOf('grand');
  if (!S.employees.length || !ps.length) { $('#view').innerHTML = emptyMsg('เพิ่มรายชื่อพนักงานและรางวัลประเภท “รางวัลใหญ่” ก่อนเริ่มจับ'); return; }
  let p = prize(ui.grandPrize);
  if (!p || p.cat !== 'grand') p = ps.find(x => left(x) > 0) || ps[0];
  ui.grandPrize = p.id;
  const pool = eligible('grand'), max = Math.min(left(p), pool.length);
  ui.grandCount = Math.max(1, Math.min(ui.grandCount, max || 1));
  const shown = ui.lastDraw.map(id => S.winners.find(w => w.id === id)).filter(w => w && w.prizeId === p.id);
  const others = S.winners.filter(w => w.prizeId === p.id && !shown.includes(w));
  $('#view').innerHTML = `
    <div class="chips">${ps.map(x => `<button class="chip ${x.id === p.id ? 'on' : ''}" data-act="gprize" data-id="${x.id}">${esc(x.name)} <small>เหลือ ${left(x)}/${x.qty}</small></button>`).join('')}</div>
    <div class="center">
      <div class="muted">${p.giver ? 'มอบโดย ' + esc(p.giver) : 'รางวัล'}</div>
      <div class="prize-title">🏆 ${esc(p.name)}</div>
      <div class="slots ${shown.length > 3 ? 'many' : ''}" id="slots">${shown.length ? shown.map(w => `
        <div class="slot won">${esc(w.empName)}<small>${esc(w.dept)}</small>
          <button class="small danger" data-act="forfeit" data-id="${w.id}">ไม่อยู่ / สละสิทธิ์</button></div>`).join('')
        : `<div class="slot rolling">? ? ?</div>`}</div>
      <div class="row mid">
        <span class="muted">จับครั้งละ</span>
        <input type="number" id="gcount" min="1" max="${max || 1}" value="${ui.grandCount}" style="width:80px">
        <span class="muted">คน · มีสิทธิ์ลุ้น ${pool.length} คน · เหลือ ${left(p)} รางวัล</span>
      </div>
      <p><button class="primary" data-act="gdraw" ${max < 1 ? 'disabled' : ''}>${left(p) < 1 ? 'รางวัลหมดแล้ว' : pool.length < 1 ? 'ไม่มีผู้มีสิทธิ์' : '🎲 จับรางวัล'}</button></p>
      ${others.length ? `<div class="muted">ผู้ได้รับรางวัลนี้แล้ว</div><div class="winlist">${others.map(w => `<span>${esc(w.empName)}</span>`).join('')}</div>` : ''}
    </div>`;
}
async function grandDraw() {
  const p = prize(ui.grandPrize), pool = eligible('grand');
  const n = Math.min(ui.grandCount, left(p), pool.length);
  if (n < 1) return;
  ui.busy = true;
  const winners = shuffle(pool).slice(0, n);
  const box = $('#slots');
  box.className = 'slots' + (n > 3 ? ' many' : '');
  box.innerHTML = winners.map(() => '<div class="slot rolling"></div>').join('');
  const slots = [...box.children];
  let stopped = 0;
  const timer = setInterval(() => { slots.forEach((s, i) => { if (i >= stopped) s.textContent = pick(pool).name; }); beep(600 + randInt(300), 0.03, 0.04); }, 70);
  await sleep(2600);
  const ids = [];
  for (let i = 0; i < n; i++) {
    stopped = i + 1;
    slots[i].className = 'slot won';
    slots[i].textContent = winners[i].name;
    ids.push(addWinner(winners[i], p, 'grand').id);
    beep(1047, 0.25, 0.12);
    await sleep(n > 5 ? 250 : 700);
  }
  clearInterval(timer);
  ui.lastDraw = ids; ui.busy = false;
  confetti(); fanfare();
  render();
}

// ---------- 2) กงล้อ ----------
const COLORS = ['#ff5d73', '#ffb72b', '#3ddc97', '#5cc8ff', '#c77dff', '#ff8fab', '#7bd389', '#f4a261'];
function wheelSegments() {
  return ui.wheelMode === 'prize'
    ? prizesOf('wheel').filter(p => left(p) > 0).map(p => ({ label: p.name, ref: p }))
    : eligible('wheel').map(e => ({ label: e.name, ref: e }));
}
// แบ่งข้อความเป็นไม่เกิน k บรรทัดให้บรรทัดยาวสุดสั้นที่สุด — split คือวิธีหาจุดตัด
const wordSeg = window.Intl && Intl.Segmenter ? new Intl.Segmenter('th', { granularity: 'word' }) : null;
const bySpace = t => t.split(/(?<= )/);
const byWord = t => (wordSeg ? [...wordSeg.segment(t)].map(s => s.segment) : bySpace(t));
function splitLines(x, text, k, split) {
  if (k === 1) return [text];
  const parts = split(text);
  let best = [text], bestW = x.measureText(text).width;
  for (let i = 1; i < parts.length; i++) {
    const cand = [parts.slice(0, i).join('').trim(), ...splitLines(x, parts.slice(i).join('').trim(), k - 1, split)];
    const w = Math.max(...cand.map(t => x.measureText(t).width));
    if (cand.every(Boolean) && w < bestW) { best = cand; bestW = w; }
  }
  return best;
}
// หาขนาดตัวอักษรใหญ่สุดที่ชื่อเต็มลงช่องได้ (1–3 บรรทัด) ถ้าเล็กสุดแล้วยังไม่พอจึงตัดท้ายด้วย …
const labelCache = new Map();
function fitLabel(x, text, r, a, maxFs) {
  const key = [text, r, a].join('|');
  if (labelCache.has(key)) return labelCache.get(key);
  const font = fs => { x.font = `500 ${fs}px Kanit, sans-serif`; };
  const minFs = Math.min(maxFs, 9), maxW = r - 14 - 40;
  // ปลายด้านในของทุกบรรทัดต้องไม่ล้ำเส้นแบ่งช่อง
  const fits = (lines, fs) => lines.every((t, i) => {
    const w = x.measureText(t).width;
    if (w > maxW) return false;
    if (a >= Math.PI) return true;
    const y = lines.length === 1 ? 0.4 * fs : (Math.abs(i - (lines.length - 1) / 2) + 0.5) * fs * 1.2;
    return (r - 14 - w) * Math.tan(a / 2) >= y;
  });
  const largest = split => {
    font(maxFs);
    const layouts = [1, 2, 3].map(k => splitLines(x, text, k, split));
    for (let fs = maxFs; fs >= minFs; fs -= 1) {
      font(fs);
      const lines = layouts.find(l => fits(l, fs));
      if (lines) return { lines, fs };
    }
    return null;
  };
  // ตัดบรรทัดที่ช่องว่างก่อน จะตัดกลางวลีก็ต่อเมื่อช่วยให้ตัวอักษรใหญ่ขึ้นมาก
  let out = largest(bySpace);
  if (!out || out.fs < maxFs * 0.65) {
    const w = largest(byWord);
    if (w && (!out || out.fs < w.fs * 0.7)) out = w;
  }
  if (!out) {
    font(minFs);
    let t = text;
    while (t.length > 1 && !fits([t + '…'], minFs)) t = t.slice(0, -1);
    out = { lines: [t + '…'], fs: minFs };
  }
  labelCache.set(key, out);
  return out;
}
function drawWheel(segs) {
  const c = $('#wheel'); if (!c) return;
  const dpr = window.devicePixelRatio || 1, size = c.clientWidth;
  c.width = c.height = size * dpr;
  const x = c.getContext('2d'), r = size / 2 - 6, n = segs.length, a = (Math.PI * 2) / n;
  x.scale(dpr, dpr); x.translate(size / 2, size / 2); x.rotate(ui.rot);
  for (let i = 0; i < n; i++) {
    x.beginPath(); x.moveTo(0, 0); x.arc(0, 0, r, i * a, (i + 1) * a); x.closePath();
    x.fillStyle = COLORS[n % COLORS.length === 1 && i === n - 1 ? 1 : i % COLORS.length]; x.fill();
    x.strokeStyle = 'rgba(0,0,0,.25)'; x.lineWidth = n > 80 ? 0.5 : 2; x.stroke();
    if (n <= 120) {
      const fs = Math.max(8, Math.min(26, r / 10, (r * a) / 1.6, 300 / Math.sqrt(n)));
      x.save(); x.rotate(i * a + a / 2); x.textAlign = 'right'; x.textBaseline = 'middle';
      const { lines, fs: size } = fitLabel(x, segs[i].label, r, a, fs);
      x.fillStyle = '#1b1035'; x.font = `500 ${size}px Kanit, sans-serif`;
      lines.forEach((t, k) => x.fillText(t, r - 14, (k - (lines.length - 1) / 2) * size * 1.2));
      x.restore();
    }
  }
  x.beginPath(); x.arc(0, 0, r, 0, Math.PI * 2); x.lineWidth = 8; x.strokeStyle = '#ffd35c'; x.stroke();
  x.beginPath(); x.arc(0, 0, 30, 0, Math.PI * 2); x.fillStyle = '#ffd35c'; x.fill();
}
function viewWheel() {
  const segs = wheelSegments(), isPrize = ui.wheelMode === 'prize';
  const awardable = prizesOf('wheel').filter(p => !p.blank && left(p) > 0);
  $('#view').innerHTML = `
    <div class="center">
      <div class="seg">
        <button data-act="wmode" data-m="prize" class="${isPrize ? 'on' : ''}">🎁 หมุนลุ้นรางวัล</button>
        <button data-act="wmode" data-m="name" class="${isPrize ? '' : 'on'}">🙋 หมุนหาผู้โชคดี</button>
      </div>
      <div class="row mid" style="margin-top:14px">${isPrize
        ? `<span class="muted">ผู้หมุน</span><input id="wspin" list="emplist" placeholder="พิมพ์/เลือกชื่อ (ไม่ใส่ก็ได้)" value="${esc(ui.wheelSpinner)}">
           <datalist id="emplist">${S.employees.filter(e => !e.out).map(e => `<option value="${esc(e.name)}">`).join('')}</datalist>`
        : `<span class="muted">รางวัลรอบนี้</span><select id="wprize"><option value="">— ไม่ผูกรางวัล —</option>${awardable.map(p =>
            `<option value="${p.id}" ${p.id === ui.wheelPrize ? 'selected' : ''}>${esc(p.name)} (เหลือ ${left(p)})</option>`).join('')}</select>`}
      </div>
      ${segs.length < 2 ? `<div class="empty">${isPrize ? 'ต้องมีรางวัลประเภท “กงล้อ” ที่ยังเหลืออย่างน้อย 2 ช่อง' : 'ต้องมีผู้มีสิทธิ์อย่างน้อย 2 คน'}<br><br><button data-act="tab" data-tab="admin">⚙️ ไปหน้าจัดการ</button></div>` : `
      <div class="wheel-wrap"><div class="pointer"></div><canvas id="wheel"></canvas></div>
      <button class="primary" data-act="spin">🎡 หมุน!</button>
      <p class="muted">${isPrize ? `${segs.length} ช่อง · ทุกช่องมีโอกาสเท่ากัน` : `${segs.length} รายชื่อ`}</p>`}
    </div>`;
  labelCache.clear();
  if (segs.length >= 2) drawWheel(segs);
}
async function spin() {
  const segs = wheelSegments(), n = segs.length;
  if (n < 2) return;
  const isPrize = ui.wheelMode === 'prize';
  let spinner = null;
  if (isPrize && ui.wheelSpinner.trim()) {
    spinner = S.employees.find(e => e.name === ui.wheelSpinner.trim());
    if (!spinner) return modal({ emoji: '🤔', title: 'ไม่พบชื่อนี้', text: 'เลือกชื่อจากรายชื่อพนักงาน หรือเว้นว่างไว้' });
  }
  ui.busy = true;
  const a = (Math.PI * 2) / n, target = randInt(n), f = 0.12 + Math.random() * 0.76;
  const TAU = Math.PI * 2, base = -Math.PI / 2 - (target + f) * a;
  const from = ui.rot, to = base + Math.ceil((from - base) / TAU + 6) * TAU;
  const dur = 5200, t0 = performance.now();
  let lastSeg = -1;
  await new Promise(done => (function frame(t) {
    const k = Math.min(1, (t - t0) / dur), e = 1 - Math.pow(1 - k, 4);
    ui.rot = from + (to - from) * e;
    drawWheel(segs);
    const seg = Math.floor((((-Math.PI / 2 - ui.rot) % TAU) + TAU) % TAU / a);
    if (seg !== lastSeg) { lastSeg = seg; beep(900, 0.02, 0.05); }
    k < 1 ? requestAnimationFrame(frame) : done();
  })(t0));
  ui.rot %= TAU; ui.busy = false;
  const hit = segs[target].ref;
  if (isPrize) {
    if (hit.blank) await modal({ emoji: '😅', title: hit.name, text: spinner ? esc(spinner.name) : '', win: false });
    else {
      addWinner(spinner, hit, 'wheel');
      await modal({ emoji: '🎁', title: hit.name, text: (spinner ? `ยินดีด้วย <b>${esc(spinner.name)}</b>` : 'ยินดีด้วย!') + (hit.giver ? `<br><small>มอบโดย ${esc(hit.giver)}</small>` : ''), win: true });
    }
    ui.wheelSpinner = '';
  } else {
    const p = prize(ui.wheelPrize);
    addWinner(hit, p && left(p) > 0 ? p : null, 'wheel');
    await modal({ emoji: '🎉', title: hit.name, text: p ? `ได้รับ <b>${esc(p.name)}</b>` : 'คือผู้โชคดี!', win: true });
  }
  render();
}

// ---------- 3) เกมให้พนักงานกดเอง ----------
function gamePrizePool() { return prizesOf('game').filter(p => left(p) > 0); }
function viewGame() {
  const g = ui.game, v = $('#view');
  if (!S.employees.length) { v.innerHTML = emptyMsg('เพิ่มรายชื่อพนักงานก่อนเริ่มเล่นเกม'); return; }
  const hasPrizes = prizesOf('game').length > 0, pool = gamePrizePool();
  const stock = hasPrizes ? `<p class="muted">ของรางวัลคงเหลือ: ${pool.length ? pool.map(p => `${esc(p.name)} ×${left(p)}`).join(' · ') : 'หมดแล้ว'}</p>` : '';
  if (hasPrizes && !pool.length) { v.innerHTML = `<div class="empty"><h2>🎁 ของรางวัลจากเกมหมดแล้ว</h2>ขอบคุณทุกคนที่ร่วมสนุก</div>`; return; }
  if (g.step === 'name') {
    v.innerHTML = `<div class="card center" style="max-width:560px;margin:30px auto">
      <h2 style="font-size:1.8rem">🎮 เกมลุ้นโชค</h2>
      <p>พิมพ์หรือเลือกชื่อของคุณ แล้วกดเล่นได้เลย</p>
      <div class="row mid"><input id="gname" list="emplist" placeholder="ชื่อของคุณ" style="font-size:1.3rem;width:300px" autocomplete="off">
      <datalist id="emplist">${S.employees.filter(e => !e.out).map(e => `<option value="${esc(e.name)}">`).join('')}</datalist></div>
      <p><button class="primary" data-act="gstart">เริ่มเล่น</button></p>
      ${stock}<p class="muted">${S.settings.gameOnce ? 'เล่นได้คนละ 1 ครั้ง' : 'เล่นได้ไม่จำกัดครั้ง'}</p></div>`;
    return;
  }
  const e = emp(g.empId), head = `<div class="center"><h2>สวัสดี ${esc(e.name)} 👋</h2>`;
  if (g.step === 'pick') {
    v.innerHTML = `${head}<p class="muted">เลือกเกมที่อยากเล่น</p><div class="games">
      <button data-act="gpick" data-g="box"><b>🎁</b>กล่องปริศนา<br><small class="muted">เลือก 1 จาก 9 กล่อง</small></button>
      <button data-act="gpick" data-g="dice"><b>🎲</b>ทอยเต๋าสู้เจ้ามือ<br><small class="muted">แต้มมากกว่าชนะ</small></button>
      <button data-act="gpick" data-g="rps"><b>✊</b>เป่ายิ้งฉุบ<br><small class="muted">ชนะคอมพิวเตอร์ให้ได้</small></button>
    </div><p><button data-act="gcancel">← ยกเลิก</button></p></div>`;
  } else if (g.type === 'box') {
    v.innerHTML = `${head}<p>เลือกกล่อง 1 ใบ — มีรางวัลซ่อนอยู่ ${g.wins.length} ใน 9 กล่อง</p>
      <div class="boxes">${Array.from({ length: 9 }, (_, i) => `<button data-act="gbox" data-i="${i}">🎁</button>`).join('')}</div></div>`;
  } else if (g.type === 'dice') {
    v.innerHTML = `${head}<div class="versus"><div><div class="muted">คุณ</div><div class="big" id="d-me">🎲🎲</div><div id="s-me">&nbsp;</div></div>
      <div><div class="muted">เจ้ามือ</div><div class="big" id="d-cpu">🎲🎲</div><div id="s-cpu">&nbsp;</div></div></div>
      <button class="primary" data-act="groll">🎲 ทอยเต๋า</button></div>`;
  } else {
    v.innerHTML = `${head}<div class="versus"><div><div class="muted">คุณ</div><div class="big" id="r-me">❔</div></div>
      <div><div class="muted">คอมพิวเตอร์</div><div class="big" id="r-cpu">❔</div></div></div>
      <div class="row mid rps">${['✊', '✋', '✌️'].map((h, i) => `<button data-act="grps" data-i="${i}">${h}</button>`).join('')}</div></div>`;
  }
}
function gameStart() {
  const name = $('#gname').value.trim(), e = S.employees.find(x => x.name === name && !x.out);
  if (!e) return modal({ emoji: '🤔', title: 'ไม่พบชื่อนี้', text: 'กรุณาเลือกชื่อจากรายการ' });
  if (S.settings.gameOnce && S.plays.some(p => p.empId === e.id))
    return modal({ emoji: '🙏', title: 'คุณเล่นไปแล้ว', text: 'เกมนี้เล่นได้คนละ 1 ครั้ง' });
  ui.game = { step: 'pick', empId: e.id }; render();
}
async function gameEnd(win) {
  const g = ui.game, e = emp(g.empId);
  S.plays.push({ empId: e.id, game: g.type, win, time: Date.now() }); save();
  if (win) {
    const pool = gamePrizePool(), units = pool.flatMap(p => Array(left(p)).fill(p));
    const p = units.length ? pick(units) : null;
    addWinner(e, p, 'game');
    await modal({ emoji: '🎉', title: 'คุณชนะ!', text: p ? `รับรางวัล <b>${esc(p.name)}</b>` : `ยินดีด้วย ${esc(e.name)}`, win: true });
  } else await modal({ emoji: '😢', title: 'เสียใจด้วย', text: 'ครั้งนี้ยังไม่ใช่ดวงของคุณ', win: false });
  ui.game = { step: 'name' }; ui.busy = false; render();
}
async function gameBox(i) {
  ui.busy = true;
  const g = ui.game, btns = [...document.querySelectorAll('.boxes button')];
  btns[i].classList.add('picked');
  await sleep(500);
  btns.forEach((b, k) => { const w = g.wins.includes(k); b.textContent = w ? '🏆' : '💨'; b.classList.toggle('win', w); });
  await sleep(1300);
  gameEnd(g.wins.includes(i));
}
const DIE = ['⚀', '⚁', '⚂', '⚃', '⚄', '⚅'];
async function gameRoll() {
  ui.busy = true;
  const roll = () => [randInt(6), randInt(6)], show = (id, d) => ($(id).textContent = DIE[d[0]] + DIE[d[1]]);
  for (let i = 0; i < 14; i++) { show('#d-me', roll()); show('#d-cpu', roll()); beep(500 + i * 30, 0.03, 0.04); await sleep(80); }
  const me = roll(), cpu = roll(), a = me[0] + me[1] + 2, b = cpu[0] + cpu[1] + 2;
  show('#d-me', me); show('#d-cpu', cpu);
  $('#s-me').textContent = a + ' แต้ม'; $('#s-cpu').textContent = b + ' แต้ม';
  await sleep(1200);
  if (a === b) { ui.busy = false; return modal({ emoji: '🤝', title: 'เสมอ!', text: 'ทอยใหม่อีกครั้ง' }); }
  gameEnd(a > b);
}
async function gameRps(i) {
  ui.busy = true;
  const H = ['✊', '✋', '✌️'], cpu = randInt(3);
  $('#r-me').textContent = H[i];
  for (let k = 0; k < 10; k++) { $('#r-cpu').textContent = H[k % 3]; beep(700, 0.03, 0.04); await sleep(90); }
  $('#r-cpu').textContent = H[cpu];
  await sleep(900);
  if (i === cpu) { ui.busy = false; return modal({ emoji: '🤝', title: 'เสมอ!', text: 'ออกใหม่อีกครั้ง' }); }
  gameEnd((i - cpu + 3) % 3 === 1); // ✋ชนะ✊, ✌️ชนะ✋, ✊ชนะ✌️
}

// ---------- 4) ผลรางวัล ----------
const MODE = { grand: '🏆 รางวัลใหญ่', wheel: '🎡 กงล้อ', game: '🎮 เกม' };
function viewResults() {
  const rows = S.winners.filter(w => !ui.resFilter || w.mode === ui.resFilter).slice().reverse();
  $('#view').innerHTML = `<div class="card"><div class="row"><h2 class="grow" style="margin:0">📋 ผลรางวัลทั้งหมด (${S.winners.length})</h2>
    <select id="rfilter"><option value="">ทุกประเภท</option>${Object.entries(MODE).map(([k, v]) => `<option value="${k}" ${ui.resFilter === k ? 'selected' : ''}>${v}</option>`).join('')}</select>
    <button data-act="csv" ${S.winners.length ? '' : 'disabled'}>⬇️ ดาวน์โหลด CSV</button></div>
    ${rows.length ? `<table><tr><th>เวลา</th><th>ชื่อ</th><th>แผนก</th><th>รางวัล</th><th>มอบโดย</th><th>ประเภท</th><th></th></tr>
    ${rows.map(w => `<tr><td>${new Date(w.time).toLocaleTimeString('th-TH', { hour: '2-digit', minute: '2-digit' })}</td><td>${esc(w.empName)}</td><td>${esc(w.dept)}</td>
      <td>${esc(w.prizeName)}</td><td>${esc(w.giver)}</td><td>${MODE[w.mode]}</td>
      <td><button class="small danger" data-act="wdel" data-id="${w.id}" title="ยกเลิกผลนี้ คืนรางวัลและสิทธิ์">ยกเลิก</button></td></tr>`).join('')}</table>`
    : '<div class="empty">ยังไม่มีผู้ได้รับรางวัล</div>'}</div>`;
}
function exportCsv() {
  const q = s => `"${String(s ?? '').replace(/"/g, '""')}"`;
  const lines = [['เวลา', 'ชื่อ', 'แผนก', 'รางวัล', 'มอบโดย', 'ประเภท'].map(q).join(',')]
    .concat(S.winners.map(w => [new Date(w.time).toLocaleString('th-TH'), w.empName, w.dept, w.prizeName, w.giver, CATS[w.mode]].map(q).join(',')));
  download('winners.csv', '\ufeff' + lines.join('\r\n'), 'text/csv');
}
function download(name, text, type) {
  const a = document.createElement('a');
  a.href = URL.createObjectURL(new Blob([text], { type })); a.download = name; a.click();
  setTimeout(() => URL.revokeObjectURL(a.href), 1000);
}

// ---------- 5) จัดการ ----------
function viewAdmin() {
  const st = S.settings, q = ui.empSearch.trim().toLowerCase();
  const emps = S.employees.filter(e => !q || (e.name + ' ' + e.dept).toLowerCase().includes(q));
  const chk = (k, t) => `<label class="chk"><input type="checkbox" data-set="${k}" ${st[k] ? 'checked' : ''}> ${t}</label>`;
  $('#view').innerHTML = `<div class="grid2">
  <div>
    <div class="card"><h2>👥 พนักงาน (${S.employees.length} คน)</h2>
      <form class="row" data-form="emp"><input class="grow" name="name" placeholder="ชื่อ-นามสกุล" required><input name="dept" placeholder="แผนก" style="width:120px"><button>+ เพิ่ม</button></form>
      <details style="margin:10px 0"><summary>เพิ่มทีละหลายคน (วางจาก Excel ได้)</summary>
        <form data-form="bulk"><textarea name="list" placeholder="บรรทัดละ 1 คน เช่น&#10;สมชาย ใจดี, บัญชี&#10;สมหญิง รักงาน, การตลาด"></textarea><button>+ เพิ่มทั้งหมด</button></form></details>
      <div class="row"><input class="grow" id="esearch" placeholder="🔍 ค้นหา" value="${esc(ui.empSearch)}">
        <button class="small danger" data-act="eclear" ${S.employees.length ? '' : 'disabled'}>ลบทั้งหมด</button></div>
      <div class="scroll"><table>${emps.map(e => `<tr class="${e.out ? 'out' : ''}"><td>${esc(e.name)}</td><td class="muted">${esc(e.dept)}</td>
        <td style="text-align:right;white-space:nowrap"><button class="small" data-act="eout" data-id="${e.id}" title="พัก/คืนสิทธิ์จับรางวัล">${e.out ? 'คืนสิทธิ์' : 'พักสิทธิ์'}</button>
        <button class="small danger" data-act="edel" data-id="${e.id}">ลบ</button></td></tr>`).join('') || '<tr><td class="muted">ไม่มีรายชื่อ</td></tr>'}</table></div>
    </div>
  </div>
  <div>
    <div class="card"><h2>🎁 รางวัล</h2>
      <form data-form="prize"><div class="row"><input class="grow" name="name" placeholder="ชื่อรางวัล เช่น iPhone" required>
        <input name="qty" type="number" min="1" value="1" style="width:70px" title="จำนวน"></div>
        <div class="row" style="margin-top:8px"><input class="grow" name="giver" placeholder="มอบโดย (เช่น CEO)">
        <select name="cat">${Object.entries(CATS).map(([k, v]) => `<option value="${k}">${v}</option>`).join('')}</select><button>+ เพิ่ม</button></div>
        <label class="chk muted"><input type="checkbox" name="blank"> เป็นช่อง “ไม่ได้รางวัล” บนกงล้อ (ไม่นับจำนวน)</label></form>
      ${Object.entries(CATS).map(([k, v]) => { const ps = prizesOf(k); return ps.length ? `<div class="muted" style="margin-top:10px">${v}</div><table>${ps.map(p => `<tr>
        <td>${esc(p.name)}${p.giver ? ` <small class="muted">· ${esc(p.giver)}</small>` : ''}</td>
        <td style="text-align:right;white-space:nowrap">${p.blank ? '<span class="muted">ช่องเปล่า</span>' : `<span class="muted">แจกแล้ว ${used(p)} /</span>
          <button class="small" data-act="pqty" data-d="-1" data-id="${p.id}" ${p.qty <= Math.max(1, used(p)) ? 'disabled' : ''}>−</button> <b>${p.qty}</b>
          <button class="small" data-act="pqty" data-d="1" data-id="${p.id}">+</button>`}
          <button class="small danger" data-act="pdel" data-id="${p.id}">ลบ</button></td></tr>`).join('')}</table>` : ''; }).join('')}
      ${S.prizes.length ? '' : '<div class="muted" style="margin-top:10px">ยังไม่มีรางวัล</div>'}
    </div>
    <div class="card"><h2>⚙️ ตั้งค่า</h2>
      <div class="row"><span class="muted">ชื่องาน</span><input class="grow" id="stitle" value="${esc(S.title)}"></div>
      ${chk('noRepeat', 'ได้รางวัลแล้วจับซ้ำไม่ได้ (รางวัลใหญ่ / กงล้อรายชื่อ)')}
      ${chk('countAll', 'นับรวมรางวัลจากทุกโหมด (ได้จากเกม/กงล้อแล้ว หมดสิทธิ์รางวัลใหญ่)')}
      ${chk('gameOnce', 'เกมลุ้นโชค เล่นได้คนละ 1 ครั้ง')}
      ${chk('sound', 'เปิดเสียงประกอบ')}
      <div class="row"><span class="muted">กล่องปริศนา: จำนวนกล่องที่มีรางวัล (จาก 9)</span><input type="number" id="swin" min="1" max="8" value="${st.winBoxes}" style="width:70px"></div>
    </div>
    <div class="card"><h2>💾 ข้อมูล</h2>
      <div class="row"><button data-act="sample">ใส่ข้อมูลตัวอย่าง</button><button data-act="backup">สำรองข้อมูล (.json)</button>
        <button data-act="restore">กู้คืนจากไฟล์</button><input type="file" id="rfile" accept=".json" hidden></div>
      <div class="row" style="margin-top:8px"><button class="danger" data-act="resetw">ล้างผลรางวัลทั้งหมด</button><button class="danger" data-act="resetall">ล้างข้อมูลทั้งหมด</button></div>
      <p class="muted" style="margin-bottom:0">ข้อมูลเก็บอยู่ในเบราว์เซอร์ของเครื่องนี้เท่านั้น แนะนำให้สำรองไว้ก่อนเริ่มงาน</p>
    </div>
  </div></div>`;
}
function addEmployees(lines) {
  const have = new Set(S.employees.map(e => e.name));
  let n = 0;
  for (const line of lines) {
    const [name, dept = ''] = line.split(/[,\t]/).map(s => s.trim());
    if (!name || have.has(name)) continue;
    have.add(name); S.employees.push({ id: uid(), name, dept, out: false }); n++;
  }
  save();
  return n;
}
function sample() {
  addEmployees(['สมชาย ใจดี, บัญชี', 'สมหญิง รักงาน, การตลาด', 'วิชัย เก่งกล้า, ไอที', 'มานี มีสุข, บุคคล', 'ปิติ ยินดี, ขาย', 'ชูใจ งามตา, การตลาด',
    'อนันต์ ทรัพย์มาก, การเงิน', 'กานดา สดใส, ไอที', 'ธนา พาเพลิน, ขาย', 'ศิริพร อ่อนหวาน, บุคคล', 'ณัฐวุฒิ มุ่งมั่น, ผลิต', 'พิมพ์ชนก แสนดี, บัญชี']);
  const add = (name, qty, giver, cat, blank = false) => S.prizes.some(p => p.name === name && p.cat === cat) || S.prizes.push({ id: uid(), name, qty, giver, cat, blank });
  add('ทองคำ 1 บาท', 1, 'ประธานบริษัท', 'grand'); add('iPhone', 1, 'CEO', 'grand'); add('ทีวี 55 นิ้ว', 2, 'กรรมการผู้จัดการ', 'grand');
  add('เงินสด 1,000 บาท', 2, '', 'wheel'); add('บัตรกำนัล 500 บาท', 3, '', 'wheel'); add('หูฟังบลูทูธ', 2, '', 'wheel'); add('เสียใจด้วยนะ', 1, '', 'wheel', true);
  add('บัตรสตาร์บัคส์ 200 บาท', 5, '', 'game'); add('ตุ๊กตา', 5, '', 'game');
  save();
}

// ---------- อีเวนต์ ----------
const A = {
  tab: d => { ui.tab = d.tab; },
  gprize: d => { ui.grandPrize = d.id; ui.lastDraw = []; },
  gdraw: () => { grandDraw(); return false; },
  forfeit: d => {
    const w = S.winners.find(x => x.id === d.id);
    if (!w || !confirm(`ยืนยันว่า ${w.empName} ไม่อยู่/สละสิทธิ์?\nรางวัลจะกลับเข้ากองกลางเพื่อจับใหม่ และชื่อนี้จะถูกพักสิทธิ์`)) return false;
    S.winners = S.winners.filter(x => x !== w);
    const e = emp(w.empId); if (e) e.out = true;
    save();
  },
  wmode: d => { ui.wheelMode = d.m; },
  spin: () => { spin(); return false; },
  gstart: () => { gameStart(); return false; },
  gcancel: () => { ui.game = { step: 'name' }; },
  gpick: d => {
    ui.game.step = 'play'; ui.game.type = d.g;
    if (d.g === 'box') ui.game.wins = shuffle([0, 1, 2, 3, 4, 5, 6, 7, 8]).slice(0, S.settings.winBoxes);
  },
  gbox: d => { gameBox(+d.i); return false; },
  groll: () => { gameRoll(); return false; },
  grps: d => { gameRps(+d.i); return false; },
  csv: () => { exportCsv(); return false; },
  wdel: d => { if (!confirm('ยกเลิกผลรางวัลนี้? รางวัลและสิทธิ์จะถูกคืน')) return false; S.winners = S.winners.filter(w => w.id !== d.id); save(); },
  eout: d => { const e = emp(d.id); e.out = !e.out; save(); },
  edel: d => { S.employees = S.employees.filter(e => e.id !== d.id); save(); },
  eclear: () => { if (!confirm('ลบรายชื่อพนักงานทั้งหมด?')) return false; S.employees = []; save(); },
  pqty: d => { const p = prize(d.id); p.qty = Math.max(1, used(p), p.qty + +d.d); save(); },
  pdel: d => {
    const p = prize(d.id);
    if (used(p) && !confirm('รางวัลนี้มีผู้ได้รับแล้ว ลบรายการรางวัล? (ผลรางวัลที่บันทึกไว้ยังอยู่)')) return false;
    S.prizes = S.prizes.filter(x => x !== p); save();
  },
  sample: () => sample(),
  backup: () => { download('lucky-draw-backup.json', JSON.stringify(S, null, 2), 'application/json'); return false; },
  restore: () => { $('#rfile').click(); return false; },
  resetw: () => { if (!confirm('ล้างผลรางวัลและประวัติการเล่นเกมทั้งหมด?')) return false; S.winners = []; S.plays = []; ui.lastDraw = []; save(); },
  resetall: () => { if (!confirm('ล้างข้อมูลทั้งหมด (พนักงาน รางวัล ผลรางวัล)?')) return false; S = blank(); ui.lastDraw = []; save(); },
};
document.addEventListener('click', ev => {
  const b = ev.target.closest('[data-act], #tabs button');
  if (!b || ui.busy || b.disabled) return;
  if (b.dataset.act) { if (A[b.dataset.act](b.dataset) !== false) render(); }
  else { ui.tab = b.dataset.tab; render(); }
});
document.addEventListener('submit', ev => {
  ev.preventDefault();
  const f = ev.target, d = new FormData(f);
  if (f.dataset.form === 'emp') {
    if (!addEmployees([d.get('name') + ',' + d.get('dept')])) alert('มีชื่อนี้อยู่แล้ว');
  } else if (f.dataset.form === 'bulk') {
    alert(`เพิ่มแล้ว ${addEmployees(String(d.get('list')).split(/\r?\n/))} คน (ชื่อซ้ำจะถูกข้าม)`);
  } else if (f.dataset.form === 'prize') {
    const name = String(d.get('name')).trim(); if (!name) return;
    const blankSlot = d.get('blank') === 'on' && d.get('cat') === 'wheel';
    S.prizes.push({ id: uid(), name, qty: Math.max(1, parseInt(d.get('qty'), 10) || 1), giver: String(d.get('giver')).trim(), cat: d.get('cat'), blank: blankSlot });
    save();
  }
  render();
});
document.addEventListener('change', ev => {
  const t = ev.target;
  if (t.dataset.set) { S.settings[t.dataset.set] = t.checked; save(); }
  else if (t.id === 'stitle') { S.title = t.value.trim() || blank().title; save(); render(); }
  else if (t.id === 'swin') { S.settings.winBoxes = Math.min(8, Math.max(1, parseInt(t.value, 10) || 3)); save(); render(); }
  else if (t.id === 'gcount') { ui.grandCount = Math.max(1, parseInt(t.value, 10) || 1); render(); }
  else if (t.id === 'wprize') ui.wheelPrize = t.value;
  else if (t.id === 'rfilter') { ui.resFilter = t.value; render(); }
  else if (t.id === 'rfile' && t.files[0]) {
    t.files[0].text().then(txt => {
      const d = JSON.parse(txt);
      if (!Array.isArray(d.employees) || !Array.isArray(d.prizes)) throw new Error('bad file');
      if (!confirm('แทนที่ข้อมูลปัจจุบันด้วยข้อมูลจากไฟล์?')) return;
      localStorage.setItem(KEY, JSON.stringify(d)); S = load(); render();
    }).catch(() => alert('ไฟล์ไม่ถูกต้อง'));
  }
});
document.addEventListener('input', ev => {
  const t = ev.target;
  if (t.id === 'wspin') ui.wheelSpinner = t.value;
  else if (t.id === 'esearch') {
    ui.empSearch = t.value; viewAdmin();
    const s = $('#esearch'); s.focus(); s.setSelectionRange(s.value.length, s.value.length);
  }
});
document.addEventListener('keydown', ev => { if (ev.key === 'Enter' && ev.target.id === 'gname') gameStart(); });
$('#fs').onclick = () => (document.fullscreenElement ? document.exitFullscreen() : document.documentElement.requestFullscreen());
document.fonts?.ready.then(() => { if (ui.tab === 'wheel' && !ui.busy) viewWheel(); });
addEventListener('resize', () => { if (ui.tab === 'wheel' && !ui.busy) viewWheel(); });
if (!S.employees.length && !S.prizes.length) ui.tab = 'admin';
render();
