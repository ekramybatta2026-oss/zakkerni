/* محفظتي — منطق التطبيق */
(function () {
  'use strict';
  var P = window.SmsParser;
  var A = window.Android || null; // جسر الأندرويد (غير موجود في المتصفح)
  var KEY = 'mahfazti.v1';

  // ===== التصنيفات =====
  var CATS = {
    food: { n: 'مطاعم وقهوة', i: '🍔', c: '#F28A32' },
    groceries: { n: 'بقالة وتموين', i: '🛒', c: '#2FA36B' },
    transport: { n: 'مواصلات ووقود', i: '⛽', c: '#3B7DD8' },
    bills: { n: 'فواتير وخدمات', i: '🧾', c: '#7137A8' },
    shopping: { n: 'تسوق', i: '🛍️', c: '#D94F8A' },
    health: { n: 'صحة', i: '💊', c: '#E0464B' },
    education: { n: 'تعليم', i: '📚', c: '#0F9FB0' },
    entertainment: { n: 'ترفيه واشتراكات', i: '🎬', c: '#9B59D0' },
    travel: { n: 'سفر', i: '✈️', c: '#1D6FA3' },
    family: { n: 'البيت والأسرة', i: '🏠', c: '#B07A3B' },
    cash: { n: 'سحب نقدي', i: '💵', c: '#6E8B3D' },
    transfer: { n: 'تحويلات', i: '↗️', c: '#5D6D7E' },
    charity: { n: 'صدقات وزكاة', i: '🤲', c: '#16A085' },
    other: { n: 'أخرى', i: '📦', c: '#9A92A6' },
    salary: { n: 'راتب', i: '💼', c: '#1E9E6A', inc: 1 },
    refund: { n: 'استرداد', i: '↩️', c: '#27AE60', inc: 1 },
    side: { n: 'دخل إضافي', i: '🎥', c: '#16A085', inc: 1 },
    other_income: { n: 'إيداع / تحويل وارد', i: '⬇️', c: '#2ECC71', inc: 1 }
  };
  var EXP_CATS = Object.keys(CATS).filter(function (k) { return !CATS[k].inc; });
  var INC_CATS = Object.keys(CATS).filter(function (k) { return CATS[k].inc; });
  var MONTHS = ['يناير', 'فبراير', 'مارس', 'أبريل', 'مايو', 'يونيو', 'يوليو', 'أغسطس', 'سبتمبر', 'أكتوبر', 'نوفمبر', 'ديسمبر'];
  var DAYS = ['الأحد', 'الاثنين', 'الثلاثاء', 'الأربعاء', 'الخميس', 'الجمعة', 'السبت'];

  // ===== الحالة =====
  var S = load();
  var ui = { tab: 'home', month: monthKey(Date.now()), filter: 'all', q: '', sheetOpen: false };

  function load() {
    var d;
    try { d = JSON.parse(localStorage.getItem(KEY) || 'null'); } catch (e) { d = null; }
    d = d || {};
    d.tx = d.tx || [];
    d.rules = d.rules || {};       // merchantKey -> category
    d.budgets = d.budgets || {};   // category -> monthly limit
    d.seen = d.seen || {};         // smsHash -> 1
    d.settings = d.settings || { autoCapture: true, dupMinutes: 15 };
    if (d.settings.dupMinutes == null) d.settings.dupMinutes = 15;
    return d;
  }
  function save() { try { localStorage.setItem(KEY, JSON.stringify(S)); } catch (e) { toast('تعذر الحفظ: ' + e.message); } }

  // ===== أدوات =====
  function $(s, r) { return (r || document).querySelector(s); }
  function esc(s) { return String(s == null ? '' : s).replace(/[&<>"']/g, function (c) { return { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]; }); }
  function fmt(n, dec) { n = +n || 0; return n.toLocaleString('en-US', { minimumFractionDigits: dec === 0 ? 0 : 2, maximumFractionDigits: dec === 0 ? 0 : 2 }); }
  function money(n, dec) { return '<span class="num">' + fmt(n, dec) + '</span> <small>ر.س</small>'; }
  function monthKey(t) { var d = new Date(t); return d.getFullYear() + '-' + ('0' + (d.getMonth() + 1)).slice(-2); }
  function monthName(k) { var p = k.split('-'); return MONTHS[+p[1] - 1] + ' ' + p[0]; }
  function shiftMonth(k, n) { var p = k.split('-'); var d = new Date(+p[0], +p[1] - 1 + n, 1); return monthKey(d); }
  function uid() { return Date.now().toString(36) + Math.random().toString(36).slice(2, 7); }
  function dayLabel(t) {
    var d = new Date(t), now = new Date();
    var a = new Date(d.getFullYear(), d.getMonth(), d.getDate()), b = new Date(now.getFullYear(), now.getMonth(), now.getDate());
    var diff = Math.round((b - a) / 864e5);
    if (diff === 0) return 'اليوم';
    if (diff === 1) return 'أمس';
    return DAYS[d.getDay()] + ' ' + d.getDate() + ' ' + MONTHS[d.getMonth()];
  }
  function timeOf(t) { var d = new Date(t); return ('0' + d.getHours()).slice(-2) + ':' + ('0' + d.getMinutes()).slice(-2); }
  function cat(k) { return CATS[k] || CATS.other; }
  var toastT;
  function toast(m) { var t = $('#toast'); t.textContent = m; t.classList.add('show'); clearTimeout(toastT); toastT = setTimeout(function () { t.classList.remove('show'); }, 2600); }

  function inMonth(tx, k) { return monthKey(tx.date) === k; }
  function counted(tx) { return !tx.ignored; }
  function monthTx(k) { return S.tx.filter(function (t) { return inMonth(t, k); }).sort(function (a, b) { return b.date - a.date; }); }
  function totals(list) {
    var r = { inc: 0, exp: 0 };
    list.forEach(function (t) { if (!counted(t)) return; if (t.type === 'income') r.inc += t.amount; else r.exp += t.amount; });
    r.net = r.inc - r.exp; return r;
  }

  // ===== كشف المكرر والمتكرر =====
  function findDuplicate(tx) {
    var win = (S.settings.dupMinutes || 15) * 60000;
    for (var i = 0; i < S.tx.length; i++) {
      var o = S.tx[i];
      if (o.id === tx.id || o.type !== tx.type || o.ignored) continue;
      if (Math.abs(o.amount - tx.amount) > 0.009) continue;
      var sameM = o.mkey && tx.mkey && o.mkey === tx.mkey;
      var closeT = Math.abs(o.date - tx.date) <= win;
      var sameDayManual = (o.source !== tx.source) && Math.abs(o.date - tx.date) <= 864e5;
      if ((sameM && closeT) || (closeT && (!o.mkey || !tx.mkey)) || sameDayManual) return o;
    }
    return null;
  }

  // متكرر = نفس التاجر في شهرين مختلفين أو أكثر بمبلغ متقارب (±20%)
  var recurringCache = null;
  function recurring() {
    if (recurringCache) return recurringCache;
    var by = {};
    S.tx.forEach(function (t) {
      if (t.type !== 'expense' || !t.mkey || t.ignored || t.cat === 'cash' || t.cat === 'transfer') return;
      (by[t.mkey] = by[t.mkey] || []).push(t);
    });
    var res = {};
    Object.keys(by).forEach(function (k) {
      var l = by[k].sort(function (a, b) { return a.date - b.date; });
      var months = {}; l.forEach(function (t) { months[monthKey(t.date)] = t; });
      var mk = Object.keys(months);
      if (mk.length < 2) return;
      var amts = mk.map(function (m) { return months[m].amount; });
      var avg = amts.reduce(function (a, b) { return a + b; }, 0) / amts.length;
      var stable = amts.every(function (a) { return Math.abs(a - avg) <= avg * 0.2 + 1; });
      if (!stable) return;
      var last = l[l.length - 1];
      res[k] = { mkey: k, merchant: last.merchant, avg: avg, count: mk.length, last: last.date, next: new Date(last.date).setMonth(new Date(last.date).getMonth() + 1), cat: last.cat };
    });
    recurringCache = res; return res;
  }
  function invalidate() { recurringCache = null; }

  // ===== إضافة عملية =====
  function addTx(tx, opts) {
    tx.id = tx.id || uid();
    tx.mkey = P.merchantKey(tx.merchant);
    if (!tx.cat) tx.cat = (tx.mkey && S.rules[tx.mkey]) || P.autoCategory(tx);
    var d = findDuplicate(tx);
    if (d) { tx.dup = d.id; }
    S.tx.push(tx); invalidate();
    if (!(opts && opts.noSave)) save();
    return tx;
  }

  function smsToTx(sms) {
    var body = sms.body || '', date = +sms.date || Date.now();
    var h = P.hash((sms.address || '') + '|' + body + '|' + Math.floor(date / 60000));
    var hb = P.hash(body); // نفس النص بالضبط = نفس الرسالة
    // نفس الرسالة (من المستقبِل ومن صندوق الوارد) = نفس النص خلال دقائق
    if (S.seen[h] || (S.seen['b' + hb] && Math.abs(S.seen['b' + hb] - date) < 10 * 60000)) return { skipped: 'seen' };
    var r = P.parse(body, sms.address);
    if (!r) return { skipped: 'notfin' };
    S.seen[h] = 1; S.seen['b' + hb] = date;
    var tx = {
      type: r.type, amount: r.amount, merchant: r.merchant, kind: r.kind, card: r.card, bank: r.bank, channel: r.channel,
      originalAmount: r.originalAmount, originalCurrency: r.originalCurrency, fxEstimated: r.fxEstimated,
      date: date, source: 'sms', sms: body, sender: sms.address || '', note: ''
    };
    return { tx: addTx(tx, { noSave: true }) };
  }

  function ingest(list, silent) {
    var added = 0, dups = 0;
    (list || []).sort(function (a, b) { return a.date - b.date; }).forEach(function (s) {
      var r = smsToTx(s);
      if (r.tx) { added++; if (r.tx.dup) dups++; }
    });
    S.settings.lastSync = Date.now();
    save();
    if (!silent || added) toast(added ? ('تمت إضافة ' + added + ' عملية' + (dups ? ' — منها ' + dups + ' محتمل تكرارها' : '')) : 'لا توجد عمليات جديدة');
    render();
    return added;
  }

  function pullPending(silent) {
    if (!A || !A.pullPending) return;
    try { var l = JSON.parse(A.pullPending() || '[]'); if (l.length) ingest(l, silent); } catch (e) { }
  }

  function syncInbox(days) {
    if (!A) { toast('القراءة من الرسائل متاحة في تطبيق الأندرويد فقط'); return; }
    if (!A.hasSmsPermission()) { window.__afterPerm = function () { syncInbox(days); }; A.requestSmsPermission(); return; }
    var since = days ? Date.now() - days * 864e5 : (S.settings.lastSync ? S.settings.lastSync - 3 * 864e5 : Date.now() - 90 * 864e5);
    var btn = $('#syncBtn'); btn.classList.add('spin');
    setTimeout(function () {
      try {
        pullPending(true);
        var l = JSON.parse(A.readInbox(since) || '[]');
        ingest(l, false);
      } catch (e) { toast('خطأ في قراءة الرسائل: ' + e.message); }
      btn.classList.remove('spin');
    }, 50);
  }

  // ===== العرض =====
  function render() {
    invalidate();
    $('#monthLabel').textContent = monthName(ui.month);
    document.querySelectorAll('nav.bottom button').forEach(function (b) { b.classList.toggle('active', b.dataset.tab === ui.tab); });
    var v = $('#view');
    v.innerHTML = ({ home: viewHome, tx: viewTx, reports: viewReports, more: viewMore })[ui.tab]();
    bindView();
  }

  function txRow(t) {
    var c = cat(t.cat), rec = recurring()[t.mkey];
    var badges = '';
    if (t.dup && !t.ignored) badges += '<span class="badge b-dup">مكررة؟</span>';
    if (t.ignored) badges += '<span class="badge b-dup">مستبعدة</span>';
    if (rec && t.type === 'expense') badges += '<span class="badge b-rec">شهرية</span>';
    var sub = [timeOf(t.date), c.n, t.card ? '•' + t.card : '', t.bank || ''].filter(Boolean).join(' · ');
    return '<div class="tx" data-id="' + t.id + '"><div class="ic" style="background:' + c.c + '1f">' + c.i + '</div>' +
      '<div class="mid"><b>' + esc(t.merchant || c.n) + badges + '</b><small>' + esc(sub) + '</small></div>' +
      '<div class="amt ' + (t.type === 'income' ? 'in' : 'out') + '"' + (t.ignored ? ' style="opacity:.45;text-decoration:line-through"' : '') + '><span class="num">' + (t.type === 'income' ? '+' : '-') + fmt(t.amount) + '</span></div></div>';
  }

  function donut(parts, total, size) {
    size = size || 132; var r = 50, C = 2 * Math.PI * r, off = 0, segs = '';
    parts.forEach(function (p) {
      var len = total ? p.v / total * C : 0;
      segs += '<circle r="' + r + '" cx="60" cy="60" fill="none" stroke="' + p.c + '" stroke-width="18" stroke-dasharray="' + len + ' ' + (C - len) + '" stroke-dashoffset="' + (-off) + '" transform="rotate(-90 60 60)"/>';
      off += len;
    });
    if (!parts.length) segs = '<circle r="50" cx="60" cy="60" fill="none" stroke="#ECE6F2" stroke-width="18"/>';
    return '<svg width="' + size + '" height="' + size + '" viewBox="0 0 120 120">' + segs +
      '<text x="60" y="56" text-anchor="middle" font-size="10" fill="#7B7287">المصروف</text>' +
      '<text x="60" y="72" text-anchor="middle" font-size="14" font-weight="800" fill="#221A2E">' + fmt(total, 0) + '</text></svg>';
  }

  function catBreakdown(list) {
    var by = {};
    list.forEach(function (t) { if (t.type === 'expense' && counted(t)) by[t.cat] = (by[t.cat] || 0) + t.amount; });
    return Object.keys(by).map(function (k) { return { k: k, v: by[k], c: cat(k).c, n: cat(k).n, i: cat(k).i }; }).sort(function (a, b) { return b.v - a.v; });
  }

  function viewHome() {
    var list = monthTx(ui.month), t = totals(list), prev = totals(monthTx(shiftMonth(ui.month, -1)));
    var h = '';
    var dups = list.filter(function (x) { return x.dup && !x.ignored; });
    if (!S.tx.length) {
      h += '<div class="alert info"><span>📩</span><div><b>ابدأ بقراءة رسائل البنك</b><br>التطبيق هيقرأ رسائل البنوك ويسجّل كل عملية دفع بالكارت تلقائيًا.</div><button data-act="sync90">ابدأ</button></div>';
    }
    if (dups.length) h += '<div class="alert"><span>⚠️</span><div><b>' + dups.length + ' عملية محتمل تكرارها</b><br>راجعها عشان الحساب يكون دقيق.</div><button data-act="showDups">راجع</button></div>';
    var diff = prev.exp ? ((t.exp - prev.exp) / prev.exp * 100) : 0;
    h += '<div class="card hero"><div class="lbl">صافي ' + monthName(ui.month) + '</div><div class="big">' + (t.net < 0 ? '−' : '') + money(Math.abs(t.net)) + '</div>' +
      '<div class="row"><div class="pill"><small>⬇ الدخل</small><b class="up">' + money(t.inc, 0) + '</b></div>' +
      '<div class="pill"><small>⬆ المصروف</small><b class="down">' + money(t.exp, 0) + '</b></div></div>' +
      (prev.exp ? '<div class="lbl" style="margin-top:10px">مصروفك ' + (diff >= 0 ? 'أعلى' : 'أقل') + ' بنسبة <b class="num">' + Math.abs(diff).toFixed(0) + '%</b> عن الشهر الماضي</div>' : '') + '</div>';

    // تنبيهات الميزانية
    var bd = catBreakdown(list), byK = {}; bd.forEach(function (b) { byK[b.k] = b.v; });
    var over = Object.keys(S.budgets).filter(function (k) { return S.budgets[k] > 0 && (byK[k] || 0) >= S.budgets[k] * 0.85; });
    over.forEach(function (k) {
      var pct = (byK[k] || 0) / S.budgets[k] * 100;
      h += '<div class="alert"><span>' + cat(k).i + '</span><div><b>' + cat(k).n + '</b>: صرفت <b class="num">' + pct.toFixed(0) + '%</b> من الميزانية' + (pct > 100 ? ' (تجاوزتها)' : '') + '</div></div>';
    });

    var top = bd.slice(0, 5), rest = bd.slice(5).reduce(function (a, b) { return a + b.v; }, 0);
    if (rest) top.push({ k: 'rest', v: rest, c: '#C9C1D4', n: 'باقي التصنيفات' });
    h += '<div class="card"><h3>المصروف حسب التصنيف <a class="link" data-go="reports">التفاصيل</a></h3>';
    h += bd.length ? '<div class="donut-wrap">' + donut(top, t.exp) + '<div class="legend">' + top.map(function (p) {
      return '<div><i style="background:' + p.c + '"></i><span>' + p.n + '</span><b class="num">' + (t.exp ? (p.v / t.exp * 100).toFixed(0) : 0) + '%</b></div>';
    }).join('') + '</div></div>' : '<div class="empty"><span class="e">🧾</span>لا توجد مصروفات في هذا الشهر</div>';
    h += '</div>';

    h += '<div class="card"><h3>آخر العمليات <a class="link" data-go="tx">عرض الكل</a></h3>' +
      (list.length ? list.slice(0, 7).map(txRow).join('') : '<div class="empty">لا توجد عمليات</div>') + '</div>';

    var rec = Object.values(recurring()).filter(function (r) { return r.next > Date.now() && r.next - Date.now() < 10 * 864e5; });
    if (rec.length) {
      h += '<div class="card"><h3>دفعات متوقعة قريبًا <small>اشتراكات ومدفوعات شهرية</small></h3>' + rec.map(function (r) {
        return '<div class="kv"><b>' + cat(r.cat).i + ' ' + esc(r.merchant) + '</b><span>' + dayLabel(r.next) + ' · <b class="num">~' + fmt(r.avg, 0) + '</b></span></div>';
      }).join('') + '</div>';
    }
    return h;
  }

  function filteredTx() {
    var q = P.normalize(ui.q.trim()).toLowerCase();
    var base = ui.filter === 'dups' ? S.tx.slice() : monthTx(ui.month);
    return base.filter(function (t) {
      if (ui.filter === 'expense' && t.type !== 'expense') return false;
      if (ui.filter === 'income' && t.type !== 'income') return false;
      if (ui.filter === 'dups' && !(t.dup && !t.ignored)) return false;
      if (ui.filter === 'sms' && t.source !== 'sms') return false;
      if (ui.filter === 'manual' && t.source === 'sms') return false;
      if (ui.filter === 'rec' && !(recurring()[t.mkey] && t.type === 'expense')) return false;
      if (ui.filter.indexOf('cat:') === 0 && t.cat !== ui.filter.slice(4)) return false;
      if (q) {
        var hay = P.normalize([t.merchant, cat(t.cat).n, t.note, t.card, t.bank, String(t.amount)].join(' ')).toLowerCase();
        if (hay.indexOf(q) < 0) return false;
      }
      return true;
    }).sort(function (a, b) { return b.date - a.date; });
  }

  function viewTx() {
    var f = [['all', 'الكل'], ['expense', 'مصروفات'], ['income', 'دخل'], ['dups', 'مكررة؟'], ['rec', 'شهرية'], ['sms', 'من الرسائل'], ['manual', 'يدوية']];
    if (ui.filter.indexOf('cat:') === 0) f.unshift([ui.filter, cat(ui.filter.slice(4)).n]);
    var h = '<input class="search" id="q" placeholder="ابحث بالتاجر، المبلغ، الكارت..." value="' + esc(ui.q) + '">' +
      '<div class="chips">' + f.map(function (x) { return '<button class="chip' + (ui.filter === x[0] ? ' on' : '') + '" data-f="' + x[0] + '">' + x[1] + '</button>'; }).join('') + '</div>';
    var list = filteredTx(), t = totals(list);
    h += '<div class="muted" style="margin:0 4px 6px">' + list.length + ' عملية · مصروف <b class="num">' + fmt(t.exp) + '</b> · دخل <b class="num">' + fmt(t.inc) + '</b></div>';
    if (!list.length) return h + '<div class="card empty"><span class="e">🔍</span>لا توجد نتائج</div>';
    var groups = [], cur = null;
    list.forEach(function (x) { var d = new Date(x.date).toDateString(); if (!cur || cur.d !== d) { cur = { d: d, t: x.date, l: [] }; groups.push(cur); } cur.l.push(x); });
    groups.forEach(function (g) {
      var s = totals(g.l);
      h += '<div class="day-h"><span>' + dayLabel(g.t) + '</span><span class="num">' + (s.exp ? '-' + fmt(s.exp) : '') + '</span></div><div class="card" style="padding:4px 12px">' + g.l.map(txRow).join('') + '</div>';
    });
    return h;
  }

  function viewReports() {
    var h = '';
    // آخر 6 شهور
    var ms = []; for (var i = 5; i >= 0; i--) ms.push(shiftMonth(ui.month, -i));
    var data = ms.map(function (m) { return totals(monthTx(m)); });
    var mx = Math.max.apply(null, data.map(function (d) { return Math.max(d.inc, d.exp); }).concat([1]));
    h += '<div class="card"><h3>الدخل والمصروف <small>آخر 6 شهور</small></h3><div class="bars">' + data.map(function (d, i) {
      return '<div class="col"><div class="pair"><div class="b bi" style="height:' + (d.inc / mx * 100) + '%"></div><div class="b bo" style="height:' + (d.exp / mx * 100) + '%"></div></div><small>' + MONTHS[+ms[i].split('-')[1] - 1].slice(0, 5) + '</small></div>';
    }).join('') + '</div><div class="keys"><span><i style="background:var(--in)"></i>دخل</span><span><i style="background:var(--o)"></i>مصروف</span></div></div>';

    var list = monthTx(ui.month), t = totals(list), bd = catBreakdown(list);
    var expDays = new Date().getDate(), isCur = ui.month === monthKey(Date.now());
    var p = ui.month.split('-'), dim = new Date(+p[0], +p[1], 0).getDate();
    var days = isCur ? expDays : dim;
    h += '<div class="card"><h3>ملخص ' + monthName(ui.month) + '</h3><div class="stat-grid">' +
      '<div class="stat"><small>متوسط الصرف اليومي</small><b>' + money(t.exp / days) + '</b></div>' +
      '<div class="stat"><small>' + (isCur ? 'المتوقع لنهاية الشهر' : 'عدد العمليات') + '</small><b>' + (isCur ? money(t.exp / days * dim, 0) : '<span class="num">' + list.length + '</span>') + '</b></div>' +
      '<div class="stat"><small>نسبة الادخار</small><b class="num">' + (t.inc ? Math.max(0, t.net / t.inc * 100).toFixed(0) : 0) + '%</b></div>' +
      '<div class="stat"><small>أكبر عملية</small><b>' + money(Math.max.apply(null, list.filter(function (x) { return x.type === 'expense' && counted(x); }).map(function (x) { return x.amount; }).concat([0])), 0) + '</b></div>' +
      '</div></div>';

    h += '<div class="card"><h3>حسب التصنيف</h3>' + (bd.length ? bd.map(function (b) {
      var lim = S.budgets[b.k], pct = lim ? b.v / lim * 100 : b.v / t.exp * 100;
      return '<div class="budget" data-cat="' + b.k + '"><div class="r"><b>' + b.i + ' ' + b.n + '</b><span><b class="num">' + fmt(b.v) + '</b>' + (lim ? ' <small>/ <span class="num">' + fmt(lim, 0) + '</span></small>' : ' <small class="num">' + (b.v / t.exp * 100).toFixed(0) + '%</small>') + '</span></div>' +
        '<div class="prog"><div class="' + (lim ? (pct > 100 ? 'over' : pct > 85 ? 'warn' : '') : '') + '" style="width:' + Math.min(100, pct) + '%;' + (lim ? '' : 'background:' + b.c) + '"></div></div></div>';
    }).join('') : '<div class="empty">لا توجد بيانات</div>') + '</div>';

    // أكثر التجار
    var by = {}; list.forEach(function (x) { if (x.type === 'expense' && counted(x) && x.mkey) { var o = by[x.mkey] = by[x.mkey] || { n: x.merchant, v: 0, c: 0, cat: x.cat }; o.v += x.amount; o.c++; } });
    var tm = Object.values(by).sort(function (a, b) { return b.v - a.v; }).slice(0, 8);
    if (tm.length) h += '<div class="card"><h3>أكثر الأماكن صرفًا</h3>' + tm.map(function (m) {
      return '<div class="kv"><b>' + cat(m.cat).i + ' ' + esc(m.n) + ' <small class="muted">×' + m.c + '</small></b><b class="num">' + fmt(m.v) + '</b></div>';
    }).join('') + '</div>';

    var rec = Object.values(recurring()).sort(function (a, b) { return b.avg - a.avg; });
    if (rec.length) {
      var sum = rec.reduce(function (a, r) { return a + r.avg; }, 0);
      h += '<div class="card"><h3>المدفوعات الشهرية المتكررة <small>~<span class="num">' + fmt(sum, 0) + '</span> شهريًا</small></h3>' + rec.map(function (r) {
        return '<div class="kv"><b>' + cat(r.cat).i + ' ' + esc(r.merchant) + ' <small class="muted">' + r.count + ' شهور</small></b><span class="num">~' + fmt(r.avg) + '</span></div>';
      }).join('') + '</div>';
    }

    // حسب الكارت
    var cards = {}; list.forEach(function (x) { if (x.type === 'expense' && counted(x)) { var k = (x.bank || 'يدوي') + (x.card ? ' •' + x.card : ''); cards[k] = (cards[k] || 0) + x.amount; } });
    var ck = Object.keys(cards);
    if (ck.length) h += '<div class="card"><h3>حسب البنك / الكارت</h3>' + ck.sort(function (a, b) { return cards[b] - cards[a]; }).map(function (k) {
      return '<div class="kv"><b>💳 ' + esc(k) + '</b><b class="num">' + fmt(cards[k]) + '</b></div>';
    }).join('') + '</div>';
    return h;
  }

  function viewMore() {
    var perm = A ? (A.hasSmsPermission() ? 'مفعّلة ✅' : 'غير مفعّلة') : 'متاحة في تطبيق الأندرويد';
    var items = [
      ['budgets', '🎯', 'الميزانيات الشهرية', 'حدد سقف لكل تصنيف وخلي التطبيق ينبهك'],
      ['smsset', '📩', 'رسائل البنك', 'صلاحية الرسائل: ' + perm],
      ['rules', '🏷️', 'قواعد التصنيف', Object.keys(S.rules).length + ' تاجر محفوظ تصنيفه'],
      ['test', '🧪', 'جرّب رسالة بنك', 'الصق رسالة وشوف التطبيق هيفهمها إزاي'],
      ['backup', '💾', 'نسخة احتياطية', 'تصدير واستيراد بياناتك (JSON)'],
      ['csv', '📊', 'تصدير Excel (CSV)', 'كل عمليات الشهر الحالي'],
      ['about', 'ℹ️', 'عن التطبيق', 'محفظتي — الإصدار 1.0']
    ];
    var h = '<div class="card">' + items.map(function (i) {
      return '<button class="list-item" data-more="' + i[0] + '"><span class="ic">' + i[1] + '</span><span class="t"><b>' + i[2] + '</b><small>' + i[3] + '</small></span><span class="go">‹</span></button>';
    }).join('') + '</div>';
    h += '<div class="card"><div class="stat-grid"><div class="stat"><small>إجمالي العمليات</small><b class="num">' + S.tx.length + '</b></div><div class="stat"><small>آخر مزامنة</small><b style="font-size:13px">' + (S.settings.lastSync ? dayLabel(S.settings.lastSync) + ' ' + timeOf(S.settings.lastSync) : '—') + '</b></div></div></div>';
    h += '<button class="btn red" data-act="wipe">مسح كل البيانات</button>';
    return h;
  }

  // ===== الورقة السفلية =====
  function openSheet(html, after) {
    var s = $('#sheet'); s.innerHTML = '<div class="grab"></div>' + html; s.scrollTop = 0;
    s.classList.add('show'); $('#sheetBg').classList.add('show'); ui.sheetOpen = true;
    if (after) after(s);
  }
  function closeSheet() { $('#sheet').classList.remove('show'); $('#sheetBg').classList.remove('show'); ui.sheetOpen = false; }

  function catPicker(type, sel) {
    var ks = type === 'income' ? INC_CATS : EXP_CATS;
    return '<div class="cat-grid">' + ks.map(function (k) { return '<button type="button" data-cat="' + k + '" class="' + (k === sel ? 'on' : '') + '"><span>' + CATS[k].i + '</span>' + CATS[k].n + '</button>'; }).join('') + '</div>';
  }

  function toLocalInput(t) { var d = new Date(t); d.setMinutes(d.getMinutes() - d.getTimezoneOffset()); return d.toISOString().slice(0, 16); }

  function txForm(tx) {
    var isNew = !tx;
    tx = tx || { type: 'expense', amount: '', merchant: '', cat: 'food', date: Date.now(), note: '', source: 'manual' };
    var h = '<h2>' + (isNew ? 'إضافة عملية' : 'تفاصيل العملية') + '</h2>';
    if (tx.dup && !tx.ignored) {
      var o = S.tx.filter(function (x) { return x.id === tx.dup; })[0];
      h += '<div class="alert"><span>⚠️</span><div><b>محتمل تكون مكررة</b><br>' + (o ? 'تشبه عملية ' + esc(o.merchant) + ' بنفس المبلغ ' + dayLabel(o.date) + ' ' + timeOf(o.date) : '') + '</div></div>' +
        '<div class="btn-row" style="margin-bottom:12px"><button class="btn o" data-x="ignore">مكررة — استبعدها</button><button class="btn ghost" data-x="notdup">ليست مكررة</button></div>';
    }
    if (tx.ignored) h += '<div class="alert info"><span>🚫</span><div>العملية مستبعدة من الحسابات</div><button data-x="restore">استرجاع</button></div>';
    h += '<div class="seg"><button data-type="expense" class="' + (tx.type === 'expense' ? 'on out' : '') + '">مصروف</button><button data-type="income" class="' + (tx.type === 'income' ? 'on in' : '') + '">دخل</button></div>' +
      '<div class="field"><input class="amount-in" id="fAmt" type="number" inputmode="decimal" step="0.01" placeholder="0.00" value="' + (tx.amount || '') + '"></div>' +
      '<div class="field"><label>التاجر / الجهة</label><input id="fMer" value="' + esc(tx.merchant) + '" placeholder="مثال: بنده، STC، راتب"></div>' +
      '<div class="field"><label>التصنيف</label><div id="fCats">' + catPicker(tx.type, tx.cat) + '</div></div>' +
      (!isNew && tx.mkey ? '<label class="chk"><input type="checkbox" id="fRule" checked> طبّق التصنيف على كل عمليات هذا التاجر (الحالية والجاية)</label>' : '') +
      '<div class="field"><label>التاريخ والوقت</label><input id="fDate" type="datetime-local" value="' + toLocalInput(tx.date) + '"></div>' +
      '<div class="field"><label>ملاحظة</label><input id="fNote" value="' + esc(tx.note) + '" placeholder="اختياري"></div>';
    if (!isNew && tx.source === 'sms') {
      h += '<div class="kv"><span>البنك</span><b>' + esc(tx.bank || tx.sender) + '</b></div>' +
        (tx.card ? '<div class="kv"><span>الكارت / الحساب</span><b class="num">•' + esc(tx.card) + '</b></div>' : '') +
        (tx.channel ? '<div class="kv"><span>طريقة الدفع</span><b>' + esc(tx.channel) + '</b></div>' : '') +
        (tx.originalCurrency ? '<div class="kv"><span>المبلغ الأصلي</span><b class="num">' + fmt(tx.originalAmount) + ' ' + tx.originalCurrency + (tx.fxEstimated ? ' (تحويل تقريبي)' : '') + '</b></div>' : '') +
        '<div class="field" style="margin-top:12px"><label>نص رسالة البنك</label><div class="sms-box">' + esc(tx.sms) + '</div></div>';
    }
    h += '<button class="btn" data-x="save">' + (isNew ? 'إضافة' : 'حفظ التعديلات') + '</button>' + (isNew ? '' : '<button class="btn red" data-x="del">حذف العملية</button>');
    openSheet(h, function (s) {
      var type = tx.type, selCat = tx.cat;
      s.querySelectorAll('.seg button').forEach(function (b) {
        b.onclick = function () {
          type = b.dataset.type;
          s.querySelectorAll('.seg button').forEach(function (x) { x.className = x === b ? 'on ' + (type === 'income' ? 'in' : 'out') : ''; });
          selCat = type === 'income' ? (CATS[selCat] && CATS[selCat].inc ? selCat : 'other_income') : (CATS[selCat] && !CATS[selCat].inc ? selCat : 'other');
          $('#fCats', s).innerHTML = catPicker(type, selCat); bindCats();
        };
      });
      function bindCats() { s.querySelectorAll('.cat-grid button').forEach(function (b) { b.onclick = function () { selCat = b.dataset.cat; s.querySelectorAll('.cat-grid button').forEach(function (x) { x.classList.toggle('on', x === b); }); }; }); }
      bindCats();
      if (isNew) setTimeout(function () { $('#fAmt', s).focus(); }, 300);
      s.querySelectorAll('[data-x]').forEach(function (b) {
        b.onclick = function () {
          var x = b.dataset.x;
          if (x === 'save') {
            var amt = parseFloat(P.normalize($('#fAmt', s).value));
            if (!(amt > 0)) { toast('اكتب المبلغ'); return; }
            var d = new Date($('#fDate', s).value).getTime() || Date.now();
            var data = { type: type, amount: +amt.toFixed(2), merchant: $('#fMer', s).value.trim(), cat: selCat, date: d, note: $('#fNote', s).value.trim() };
            if (isNew) { data.source = 'manual'; addTx(data); toast('تمت الإضافة'); ui.month = monthKey(d); }
            else {
              Object.keys(data).forEach(function (k) { tx[k] = data[k]; });
              tx.mkey = P.merchantKey(tx.merchant);
              var rule = $('#fRule', s);
              if (rule && rule.checked && tx.mkey) {
                S.rules[tx.mkey] = selCat;
                S.tx.forEach(function (o) { if (o.mkey === tx.mkey && o.type === tx.type) o.cat = selCat; });
              }
              save(); toast('تم الحفظ');
            }
          } else if (x === 'del') {
            if (!confirm('حذف العملية نهائيًا؟')) return;
            S.tx = S.tx.filter(function (o) { return o.id !== tx.id; });
            S.tx.forEach(function (o) { if (o.dup === tx.id) delete o.dup; });
            save(); toast('تم الحذف');
          } else if (x === 'ignore') { tx.ignored = true; save(); toast('تم استبعادها من الحسابات'); }
          else if (x === 'notdup') { delete tx.dup; tx.notDup = true; save(); toast('تمام، اتسجلت كعملية مستقلة'); }
          else if (x === 'restore') { delete tx.ignored; delete tx.dup; save(); toast('تم الاسترجاع'); }
          closeSheet(); render();
        };
      });
    });
  }

  function budgetsSheet() {
    var spent = {}; catBreakdown(monthTx(monthKey(Date.now()))).forEach(function (b) { spent[b.k] = b.v; });
    var h = '<h2>الميزانيات الشهرية</h2><p class="muted">اكتب الحد الأقصى لكل تصنيف (اتركه فاضي لو مش عاوز حد).</p>' +
      EXP_CATS.map(function (k) {
        return '<div class="field" style="display:flex;align-items:center;gap:10px"><label style="flex:1;margin:0;font-size:14px;color:var(--ink)">' + CATS[k].i + ' ' + CATS[k].n + '<br><small class="muted">صرفت هذا الشهر: <span class="num">' + fmt(spent[k] || 0, 0) + '</span></small></label>' +
          '<input style="width:120px;direction:ltr;text-align:center" type="number" inputmode="numeric" data-b="' + k + '" value="' + (S.budgets[k] || '') + '" placeholder="—"></div>';
      }).join('') + '<button class="btn" id="saveB">حفظ</button>';
    openSheet(h, function (s) {
      $('#saveB', s).onclick = function () {
        s.querySelectorAll('[data-b]').forEach(function (i) { var v = parseFloat(i.value); if (v > 0) S.budgets[i.dataset.b] = v; else delete S.budgets[i.dataset.b]; });
        save(); closeSheet(); render(); toast('تم حفظ الميزانيات');
      };
    });
  }

  function smsSheet() {
    var has = A && A.hasSmsPermission();
    var h = '<h2>رسائل البنك</h2>' +
      '<div class="kv"><span>صلاحية قراءة الرسائل</span><b>' + (A ? (has ? 'مفعّلة ✅' : 'غير مفعّلة ❌') : 'غير متاحة في المتصفح') + '</b></div>' +
      '<label class="chk" style="margin-top:12px"><input type="checkbox" id="auto" ' + (S.settings.autoCapture ? 'checked' : '') + '> تسجيل العمليات تلقائيًا أول ما توصل رسالة البنك (حتى لو التطبيق مقفول)</label>' +
      '<div class="field"><label>اعتبر العمليتين مكررتين لو بنفس المبلغ والتاجر خلال (دقيقة)</label><input id="dupM" type="number" value="' + S.settings.dupMinutes + '" style="direction:ltr"></div>' +
      (has ? '' : '<button class="btn o" data-x="perm">تفعيل صلاحية الرسائل</button>') +
      '<button class="btn" data-x="d30">قراءة رسائل آخر 30 يوم</button>' +
      '<button class="btn ghost" data-x="d180">قراءة رسائل آخر 6 شهور</button>' +
      '<button class="btn ghost" data-x="d365">قراءة رسائل آخر سنة</button>' +
      '<p class="muted" style="margin-top:12px">🔒 الرسائل بتتقرأ وتتحلل على موبايلك فقط، ومفيش أي بيانات بتطلع برّه الجهاز. رسائل رموز التحقق (OTP) والإعلانات والعمليات المرفوضة بيتم تجاهلها تلقائيًا. نفس الرسالة مستحيل تتسجل مرتين.</p>';
    openSheet(h, function (s) {
      $('#auto', s).onchange = function () { S.settings.autoCapture = this.checked; save(); if (A && A.setAutoCapture) A.setAutoCapture(this.checked); };
      $('#dupM', s).onchange = function () { S.settings.dupMinutes = Math.max(1, +this.value || 15); save(); };
      s.querySelectorAll('[data-x]').forEach(function (b) {
        b.onclick = function () {
          var x = b.dataset.x;
          if (x === 'perm') { if (A) { window.__afterPerm = function () { smsSheet(); }; A.requestSmsPermission(); } return; }
          closeSheet(); syncInbox(+x.slice(1));
        };
      });
    });
  }

  function rulesSheet() {
    var ks = Object.keys(S.rules);
    var h = '<h2>قواعد التصنيف</h2><p class="muted">لما تغيّر تصنيف عملية وتختار "طبّق على كل عمليات التاجر"، القاعدة بتتحفظ هنا.</p>' +
      (ks.length ? ks.map(function (k) { return '<div class="kv"><b>' + esc(k) + '</b><span>' + cat(S.rules[k]).i + ' ' + cat(S.rules[k]).n + ' <button data-del="' + esc(k) + '" style="color:var(--out);margin-inline-start:8px">✕</button></span></div>'; }).join('') : '<div class="empty">لا توجد قواعد بعد</div>');
    openSheet(h, function (s) {
      s.querySelectorAll('[data-del]').forEach(function (b) { b.onclick = function () { delete S.rules[b.dataset.del]; save(); rulesSheet(); }; });
    });
  }

  function testSheet() {
    var h = '<h2>جرّب رسالة بنك</h2><div class="field"><textarea id="tBody" rows="6" placeholder="الصق نص رسالة البنك هنا"></textarea></div><button class="btn" id="tGo">حلّل الرسالة</button><div id="tOut" style="margin-top:12px"></div>';
    openSheet(h, function (s) {
      $('#tGo', s).onclick = function () {
        var body = $('#tBody', s).value, r = P.parse(body, '');
        var out = $('#tOut', s);
        if (!r) { out.innerHTML = '<div class="alert"><span>🤔</span><div>الرسالة دي مش عملية مالية (أو صيغتها غير مدعومة). لو هي عملية فعلًا، ابعت لي نصها وأضيف صيغتها.</div></div>'; return; }
        var c = P.autoCategory(r);
        out.innerHTML = ['النوع:' + (r.type === 'income' ? 'دخل ⬇' : 'مصروف ⬆') + ' — ' + r.kind, 'المبلغ:' + fmt(r.amount) + ' ر.س' + (r.originalCurrency ? ' (' + r.originalAmount + ' ' + r.originalCurrency + ')' : ''), 'التاجر:' + r.merchant, 'التصنيف:' + cat(c).i + ' ' + cat(c).n, 'الكارت:' + (r.card || '—'), 'البنك:' + (r.bank || '—'), 'الطريقة:' + (r.channel || '—')]
          .map(function (l) { var p = l.split(':'); return '<div class="kv"><span>' + p[0] + '</span><b>' + esc(p.slice(1).join(':')) + '</b></div>'; }).join('') +
          '<button class="btn o" id="tAdd" style="margin-top:12px">أضفها لعملياتي</button>';
        $('#tAdd', s).onclick = function () { var n = ingest([{ address: 'manual-paste', body: body, date: Date.now() }]); closeSheet(); };
      };
    });
  }

  function saveFile(name, mime, content) {
    if (A && A.saveFile) { var p = A.saveFile(name, mime, content); toast(p ? 'اتحفظ في التنزيلات: ' + name : 'تعذر الحفظ'); return; }
    var a = document.createElement('a'); a.href = URL.createObjectURL(new Blob([content], { type: mime })); a.download = name; a.click();
  }
  function stamp() { var d = new Date(); return d.getFullYear() + '-' + ('0' + (d.getMonth() + 1)).slice(-2) + '-' + ('0' + d.getDate()).slice(-2); }

  function backupSheet() {
    var h = '<h2>نسخة احتياطية</h2><p class="muted">احفظ نسخة من بياناتك بشكل دوري — لو مسحت التطبيق أو غيرت الموبايل تقدر ترجّعها.</p>' +
      '<button class="btn" data-x="exp">تصدير نسخة احتياطية</button><button class="btn ghost" data-x="imp">استيراد نسخة احتياطية</button>';
    openSheet(h, function (s) {
      s.querySelectorAll('[data-x]').forEach(function (b) {
        b.onclick = function () {
          if (b.dataset.x === 'exp') saveFile('mahfazti-backup-' + stamp() + '.json', 'application/json', JSON.stringify(S));
          else { if (A && A.pickFile) A.pickFile(); else $('#fileIn').click(); }
        };
      });
    });
  }

  function restore(text) {
    try {
      var d = JSON.parse(text);
      if (!d || !Array.isArray(d.tx)) throw new Error('ملف غير صالح');
      if (!confirm('استيراد ' + d.tx.length + ' عملية؟ (هتندمج مع بياناتك الحالية بدون تكرار)')) return;
      var ids = {}; S.tx.forEach(function (t) { ids[t.id] = 1; });
      var n = 0; d.tx.forEach(function (t) { if (!ids[t.id]) { S.tx.push(t); n++; } });
      Object.assign(S.rules, d.rules || {}); Object.assign(S.budgets, d.budgets || {}); Object.assign(S.seen, d.seen || {});
      save(); closeSheet(); render(); toast('تم استيراد ' + n + ' عملية');
    } catch (e) { toast('تعذر الاستيراد: ' + e.message); }
  }
  window.onFilePicked = function (text) { if (text) restore(text); };
  $('#fileIn').onchange = function () { var f = this.files[0]; if (!f) return; var r = new FileReader(); r.onload = function () { restore(r.result); }; r.readAsText(f); this.value = ''; };

  function exportCsv() {
    var rows = [['التاريخ', 'الوقت', 'النوع', 'المبلغ', 'التاجر', 'التصنيف', 'البنك', 'الكارت', 'طريقة الدفع', 'المصدر', 'مستبعدة', 'ملاحظة']];
    monthTx(ui.month).slice().reverse().forEach(function (t) {
      var d = new Date(t.date);
      rows.push([d.getFullYear() + '-' + (d.getMonth() + 1) + '-' + d.getDate(), timeOf(t.date), t.type === 'income' ? 'دخل' : 'مصروف', t.amount, t.merchant, cat(t.cat).n, t.bank || '', t.card || '', t.channel || '', t.source === 'sms' ? 'رسالة بنك' : 'يدوي', t.ignored ? 'نعم' : '', t.note || '']);
    });
    var csv = '﻿' + rows.map(function (r) { return r.map(function (c) { c = String(c == null ? '' : c); return /[",\n]/.test(c) ? '"' + c.replace(/"/g, '""') + '"' : c; }).join(','); }).join('\r\n');
    saveFile('mahfazti-' + ui.month + '.csv', 'text/csv', csv);
  }

  // ===== الأحداث =====
  function bindView() {
    var v = $('#view');
    v.querySelectorAll('.tx').forEach(function (r) { r.onclick = function () { var t = S.tx.filter(function (x) { return x.id === r.dataset.id; })[0]; if (t) txForm(t); }; });
    v.querySelectorAll('[data-go]').forEach(function (b) { b.onclick = function () { ui.tab = b.dataset.go; render(); scrollTo(0, 0); }; });
    v.querySelectorAll('[data-f]').forEach(function (b) { b.onclick = function () { ui.filter = b.dataset.f; render(); }; });
    v.querySelectorAll('.budget[data-cat]').forEach(function (b) { b.onclick = function () { ui.filter = 'cat:' + b.dataset.cat; ui.tab = 'tx'; render(); scrollTo(0, 0); }; });
    var q = $('#q', v);
    if (q) q.oninput = function () { ui.q = this.value; var pos = this.selectionStart; render(); var n = $('#q'); n.focus(); n.setSelectionRange(pos, pos); };
    v.querySelectorAll('[data-act]').forEach(function (b) {
      b.onclick = function () {
        var a = b.dataset.act;
        if (a === 'sync90') syncInbox(90);
        else if (a === 'showDups') { ui.tab = 'tx'; ui.filter = 'dups'; render(); }
        else if (a === 'wipe') { if (confirm('مسح كل العمليات والإعدادات؟ لا يمكن التراجع.') && confirm('متأكد؟ يفضّل تعمل نسخة احتياطية الأول.')) { localStorage.removeItem(KEY); S = load(); render(); toast('تم مسح البيانات'); } }
      };
    });
    v.querySelectorAll('[data-more]').forEach(function (b) {
      b.onclick = function () {
        ({ budgets: budgetsSheet, smsset: smsSheet, rules: rulesSheet, test: testSheet, backup: backupSheet, csv: exportCsv,
          about: function () { openSheet('<h2>محفظتي</h2><p>تطبيق إدارة مالية شخصية بيقرأ رسائل البنوك السعودية ويسجّل مصروفاتك ودخلك تلقائيًا، ويكشف العمليات المكررة والمدفوعات الشهرية.</p><p class="muted">البنوك المدعومة: الراجحي، الأهلي، الرياض، الإنماء، ساب، البلاد، الفرنسي، العربي، الجزيرة، الاستثمار، STC Bank، urpay، D360 وغيرها — وأي رسالة فيها مبلغ وكلمة شراء/خصم/إيداع.</p><p class="muted">كل البيانات محفوظة على جهازك فقط.</p>'); } })[b.dataset.more]();
      };
    });
  }

  document.querySelectorAll('nav.bottom button').forEach(function (b) {
    b.onclick = function () {
      if (b.dataset.tab === 'add') { txForm(null); return; }
      ui.tab = b.dataset.tab; if (ui.tab !== 'tx' && ui.filter.indexOf('cat:') === 0) ui.filter = 'all';
      render(); scrollTo(0, 0);
    };
  });
  $('#prevMonth').onclick = function () { ui.month = shiftMonth(ui.month, -1); render(); };
  $('#nextMonth').onclick = function () { ui.month = shiftMonth(ui.month, 1); render(); };
  $('#syncBtn').onclick = function () { syncInbox(0); };
  $('#sheetBg').onclick = closeSheet;

  // ===== استدعاءات من الأندرويد =====
  window.handleBack = function () {
    if (ui.sheetOpen) { closeSheet(); return true; }
    if (ui.tab !== 'home') { ui.tab = 'home'; ui.filter = 'all'; render(); return true; }
    return false;
  };
  window.onSmsPermission = function (ok) {
    if (ok) { toast('تم تفعيل الصلاحية'); var f = window.__afterPerm; window.__afterPerm = null; if (f) f(); }
    else toast('بدون الصلاحية مش هيقدر التطبيق يقرأ رسائل البنك');
  };
  window.onAppResume = function () { pullPending(false); };
  window.onNewSms = function () { pullPending(false); };

  // وضع العرض في المتصفح: بيانات تجريبية
  window.__loadDemo = function () {
    var now = Date.now(), D = 864e5, demo = [
      ['AlRajhiBank', 'إيداع راتب\nالمبلغ: 14,500.00 SAR\nالحساب: **3301', -6],
      ['AlRajhiBank', 'شراء عبر نقاط البيع\nبطاقة: 4567;مدى-أبل باي\nمبلغ: SAR 312.40\nلدى: PANDA RETAIL CO', -5],
      ['AlRajhiBank', 'شراء عبر نقاط البيع\nبطاقة: 4567;مدى-أبل باي\nمبلغ: SAR 312.40\nلدى: PANDA RETAIL CO ', -5],
      ['SNB-AlAhli', 'شراء\nعبر:*8812\nبـ:23.00 SAR\nمن:STARBUCKS OLAYA', -4],
      ['AlRajhiBank', 'سداد فاتورة\nالمفوتر: STC\nالمبلغ: 230.00 SAR', -4],
      ['AlRajhiBank', 'شراء إنترنت\nبطاقة: 4567;فيزا\nمبلغ: USD 15.49\nلدى: NETFLIX.COM', -3],
      ['SAB', 'POS Purchase\nCard: **9921\nAmount: SAR 150.00\nMerchant: ALDREES PETROL', -2],
      ['AlRajhiBank', 'شراء عبر نقاط البيع\nبطاقة: 4567;مدى\nمبلغ: SAR 86.75\nلدى: AL NAHDI PHARMACY', -1],
      ['AlRajhiBank', 'شراء إنترنت\nبطاقة: 4567;مدى\nمبلغ: SAR 64.00\nلدى: HUNGERSTATION', 0],
      ['AlRajhiBank', 'شراء إنترنت\nبطاقة: 4567;فيزا\nمبلغ: USD 15.49\nلدى: NETFLIX.COM', -33],
      ['AlRajhiBank', 'شراء عبر نقاط البيع\nبطاقة: 4567;مدى\nمبلغ: SAR 1,240.00\nلدى: JARIR BOOKSTORE', -36],
      ['AlRajhiBank', 'إيداع راتب\nالمبلغ: 14,500.00 SAR', -36]
    ].map(function (d, i) { return { address: d[0], body: d[1], date: now + d[2] * D - i * 3e5 }; });
    ingest(demo);
  };

  render();
  if (A) {
    if (A.setAutoCapture) A.setAutoCapture(!!S.settings.autoCapture);
    pullPending(true);
  }
})();
