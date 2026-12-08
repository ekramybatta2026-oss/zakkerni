/* محفظتي 1.1 — منطق التطبيق */
(function () {
  'use strict';
  var P = window.SmsParser;
  var A = window.Android || null; // جسر الأندرويد (غير موجود في المتصفح)
  var KEY = 'mahfazti.v1';
  var DATA_VERSION = 2;

  // ===== الفئات =====
  var BASE_CATS = {
    food: { n: 'طعام ومطاعم', i: '🍔', c: '#F28A32' },
    groceries: { n: 'سوبرماركت وبقالة', i: '🛒', c: '#2FA36B' },
    car: { n: 'السيارة والوقود', i: '🚗', c: '#3B7DD8' },
    transport: { n: 'مواصلات وتوصيل', i: '🚕', c: '#5DADE2' },
    rent: { n: 'إيجار وسكن', i: '🏠', c: '#8E44AD' },
    utilities: { n: 'كهرباء ومياه', i: '💡', c: '#F1C40F' },
    telecom: { n: 'اتصالات وإنترنت', i: '📱', c: '#7137A8' },
    subscriptions: { n: 'اشتراكات', i: '🔁', c: '#9B59D0' },
    clothes: { n: 'ملابس وأحذية', i: '👕', c: '#D94F8A' },
    online: { n: 'تسوق أونلاين', i: '📦', c: '#E67E22' },
    electronics: { n: 'إلكترونيات', i: '💻', c: '#34495E' },
    home: { n: 'البيت والأثاث', i: '🛋️', c: '#B07A3B' },
    health: { n: 'صحة وصيدلية', i: '💊', c: '#E0464B' },
    personal: { n: 'عناية شخصية', i: '💈', c: '#C0392B' },
    education: { n: 'تعليم ومدارس', i: '📚', c: '#0F9FB0' },
    family: { n: 'الأسرة والأولاد', i: '👨‍👩‍👦', c: '#16A085' },
    entertainment: { n: 'ترفيه وخروجات', i: '🎡', c: '#AF7AC5' },
    travel: { n: 'سفر', i: '✈️', c: '#1D6FA3' },
    government: { n: 'رسوم حكومية', i: '🏛️', c: '#566573' },
    installments: { n: 'أقساط وتقسيط', i: '🗓️', c: '#A04000' },
    charity: { n: 'صدقات وزكاة', i: '🤲', c: '#138D75' },
    cash: { n: 'سحب نقدي', i: '💵', c: '#6E8B3D' },
    transfer: { n: 'تحويلات', i: '↗️', c: '#5D6D7E' },
    other: { n: 'أخرى', i: '🧩', c: '#9A92A6' },
    salary: { n: 'راتب', i: '💼', c: '#1E9E6A', inc: 1 },
    refund: { n: 'استرداد', i: '↩️', c: '#27AE60', inc: 1 },
    side: { n: 'دخل إضافي', i: '🎥', c: '#16A085', inc: 1 },
    other_income: { n: 'إيداع / تحويل وارد', i: '⬇️', c: '#2ECC71', inc: 1 }
  };
  var CATS = {}, EXP_CATS = [], INC_CATS = [];
  var MONTHS = ['يناير', 'فبراير', 'مارس', 'أبريل', 'مايو', 'يونيو', 'يوليو', 'أغسطس', 'سبتمبر', 'أكتوبر', 'نوفمبر', 'ديسمبر'];
  var DAYS = ['الأحد', 'الاثنين', 'الثلاثاء', 'الأربعاء', 'الخميس', 'الجمعة', 'السبت'];
  var EMOJIS = ['🍔', '🛒', '🚗', '🏠', '💡', '📱', '👕', '💊', '📚', '👨‍👩‍👦', '🎁', '🕌', '🐑', '⚽', '🎮', '🐱', '🧒', '🧹', '🛠️', '💳', '🏋️', '📸', '🎙️', '🌴'];
  var COLORS = ['#F28A32', '#7137A8', '#2FA36B', '#3B7DD8', '#D94F8A', '#E0464B', '#0F9FB0', '#B07A3B', '#16A085', '#566573'];

  function rebuildCats() {
    CATS = {};
    Object.keys(BASE_CATS).forEach(function (k) { CATS[k] = BASE_CATS[k]; });
    Object.keys(S.customCats).forEach(function (k) { CATS[k] = S.customCats[k]; });
    EXP_CATS = Object.keys(CATS).filter(function (k) { return !CATS[k].inc; });
    // "أخرى" و"تحويلات" و"سحب" في الآخر
    ['cash', 'transfer', 'other'].forEach(function (k) { EXP_CATS.splice(EXP_CATS.indexOf(k), 1); EXP_CATS.push(k); });
    INC_CATS = Object.keys(CATS).filter(function (k) { return CATS[k].inc; });
  }

  // ===== الحالة =====
  var S = load();
  rebuildCats();
  migrate();
  var ui = { tab: 'home', month: periodKey(Date.now()), filter: 'all', q: '', sheetOpen: false, storeSort: 'amount' };

  function load() {
    var d;
    try { d = JSON.parse(localStorage.getItem(KEY) || 'null'); } catch (e) { d = null; }
    d = d || { v: DATA_VERSION };
    d.tx = d.tx || [];
    d.rules = d.rules || {};       // storeKey -> category (قرار المستخدم)
    d.kwRules = d.kwRules || [];   // [{kw, cat}] لو اسم التاجر فيه الكلمة
    d.aliases = d.aliases || {};   // storeKey -> اسم يختاره المستخدم
    d.customCats = d.customCats || {};
    d.budgets = d.budgets || {};
    d.seen = d.seen || {};
    d.settings = d.settings || {};
    var st = d.settings;
    if (st.autoCapture == null) st.autoCapture = true;
    if (st.dupMinutes == null) st.dupMinutes = 15;
    if (st.startDay == null) st.startDay = 1;
    return d;
  }
  function save() { try { localStorage.setItem(KEY, JSON.stringify(S)); } catch (e) { toast('تعذر الحفظ: ' + e.message); } }

  // ===== أدوات =====
  function $(s, r) { return (r || document).querySelector(s); }
  function esc(s) { return String(s == null ? '' : s).replace(/[&<>"']/g, function (c) { return { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]; }); }
  function fmt(n, dec) { n = +n || 0; return n.toLocaleString('en-US', { minimumFractionDigits: dec === 0 ? 0 : 2, maximumFractionDigits: dec === 0 ? 0 : 2 }); }
  function money(n, dec) { return '<span class="num">' + fmt(n, dec) + '</span> <small>ر.س</small>'; }
  function uid() { return Date.now().toString(36) + Math.random().toString(36).slice(2, 7); }
  function cat(k) { return CATS[k] || CATS.other; }
  var toastT;
  function toast(m) { var t = $('#toast'); t.textContent = m; t.classList.add('show'); clearTimeout(toastT); toastT = setTimeout(function () { t.classList.remove('show'); }, 2800); }
  function timeOf(t) { var d = new Date(t); return ('0' + d.getHours()).slice(-2) + ':' + ('0' + d.getMinutes()).slice(-2); }
  function dayLabel(t) {
    var d = new Date(t), now = new Date();
    var a = new Date(d.getFullYear(), d.getMonth(), d.getDate()), b = new Date(now.getFullYear(), now.getMonth(), now.getDate());
    var diff = Math.round((b - a) / 864e5);
    if (diff === 0) return 'اليوم';
    if (diff === 1) return 'أمس';
    return DAYS[d.getDay()] + ' ' + d.getDate() + ' ' + MONTHS[d.getMonth()];
  }
  function shortDate(t) { var d = new Date(t); return d.getDate() + ' ' + MONTHS[d.getMonth()]; }

  // ===== الفترة الشهرية (من يوم البداية لحد اليوم اللي قبله في الشهر التالي) =====
  function ymKey(y, m) { var d = new Date(y, m, 1); return d.getFullYear() + '-' + ('0' + (d.getMonth() + 1)).slice(-2); }
  function periodKey(t) {
    var d = new Date(t), sd = S.settings.startDay || 1;
    var y = d.getFullYear(), m = d.getMonth();
    if (d.getDate() < sd) m -= 1;
    return ymKey(y, m);
  }
  function periodRange(k) {
    var p = k.split('-'), y = +p[0], m = +p[1] - 1, sd = S.settings.startDay || 1;
    return [new Date(y, m, sd).getTime(), new Date(y, m + 1, sd).getTime()];
  }
  function shiftMonth(k, n) { var p = k.split('-'); return ymKey(+p[0], +p[1] - 1 + n); }
  // لو الشهر بيبدأ بعد يوم 15 (مثلًا يوم الراتب 27)، الفترة بتتسمى باسم الشهر اللي أغلبها فيه
  function monthName(k) { if ((S.settings.startDay || 1) > 15) k = shiftMonth(k, 1); var p = k.split('-'); return MONTHS[+p[1] - 1] + ' ' + p[0]; }
  function periodLabel(k) {
    var r = periodRange(k), end = Math.min(r[1] - 1, Date.now());
    if (r[0] > Date.now()) end = r[1] - 1;
    return 'من ' + shortDate(r[0]) + ' إلى ' + (end < r[1] - 1 && k === periodKey(Date.now()) ? 'اليوم' : shortDate(r[1] - 1));
  }
  function monthTx(k) {
    var r = periodRange(k);
    return S.tx.filter(function (t) { return t.date >= r[0] && t.date < r[1]; }).sort(function (a, b) { return b.date - a.date; });
  }
  function counted(tx) { return !tx.ignored; }
  function totals(list) {
    var r = { inc: 0, exp: 0 };
    list.forEach(function (t) { if (!counted(t)) return; if (t.type === 'income') r.inc += t.amount; else r.exp += t.amount; });
    r.net = r.inc - r.exp; return r;
  }

  // ===== المتجر والفئة =====
  function storeOf(merchant) {
    var k = P.merchantKey(merchant);
    return { key: k, name: (k && S.aliases[k]) || P.storeName(merchant) };
  }
  function categorize(tx) {
    if (tx.mkey && S.rules[tx.mkey] && CATS[S.rules[tx.mkey]]) return S.rules[tx.mkey];
    var hay = P.normalize((tx.merchant || '') + ' ' + (tx.store || '') + ' ' + (tx.note || '')).toLowerCase();
    for (var i = 0; i < S.kwRules.length; i++) {
      var r = S.kwRules[i], kw = P.normalize(r.kw).toLowerCase().trim();
      if (kw && hay.indexOf(kw) >= 0 && CATS[r.cat] && !!CATS[r.cat].inc === (tx.type === 'income')) return r.cat;
    }
    return P.autoCategory(tx);
  }
  function applyStore(tx) {
    var s = storeOf(tx.merchant || '');
    tx.mkey = s.key; tx.store = s.name || tx.merchant || '';
  }

  // ===== كشف التكرار =====
  // قوي: نفس النوع والمبلغ ونفس المتجر (أو نفس الكارت) خلال دقائق، والاتنين من رسائل البنك → يُستبعد تلقائيًا
  // ضعيف: عملية يدوية + عملية من رسالة بنفس المبلغ في نفس اليوم → تنبيه بس
  function findDuplicate(tx, pool) {
    var win = (S.settings.dupMinutes || 15) * 60000, weak = null;
    pool = pool || S.tx;
    for (var i = 0; i < pool.length; i++) {
      var o = pool[i];
      if (o === tx || o.id === tx.id || o.type !== tx.type || o.ignored) continue;
      if (Math.abs(o.amount - tx.amount) > 0.009) continue;
      var dt = Math.abs(o.date - tx.date);
      var sameStore = o.mkey && tx.mkey && o.mkey === tx.mkey;
      var sameCard = o.card && tx.card && o.card === tx.card;
      var bothSms = o.source === 'sms' && tx.source === 'sms';
      if (bothSms && dt <= win && (sameStore || (sameCard && dt <= 5 * 60000) || ((!o.mkey || !tx.mkey) && dt <= 5 * 60000))) return { o: o, strong: true };
      if (!weak && o.source !== tx.source && dt <= 864e5 && (sameStore || !o.mkey || !tx.mkey || o.source === 'manual' || tx.source === 'manual')) weak = { o: o, strong: false };
      if (!weak && bothSms && dt <= 3 * 60000) weak = { o: o, strong: false };
    }
    return weak;
  }
  function markDup(tx, pool) {
    if (tx.notDup) return;
    var d = findDuplicate(tx, pool);
    if (!d) return;
    tx.dup = d.o.id;
    if (d.strong) { tx.ignored = true; tx.autoDup = true; }
  }

  // ===== تحديث البيانات القديمة (نسخة 1.0 → 1.1) =====
  function migrate() {
    if ((S.v || 1) >= DATA_VERSION) return;
    var oldRules = S.rules || {}, newRules = {};
    S.tx.sort(function (a, b) { return a.date - b.date; });
    var done = [];
    S.tx.forEach(function (t) {
      var userCat = t.userCat || (t.mkey && oldRules[t.mkey] === t.cat);
      applyStore(t);
      if (userCat && CATS[t.cat]) { t.userCat = true; newRules[t.mkey] = t.cat; }
      else t.cat = categorize(t);
      if (!t.notDup && !(t.ignored && !t.autoDup && !t.dup)) {
        if (t.autoDup) { delete t.ignored; delete t.autoDup; }
        delete t.dup;
        markDup(t, done);
      }
      done.push(t);
    });
    S.rules = newRules;
    // بصمات الرسائل بالصيغة الجديدة
    S.tx.forEach(function (t) { if (t.sms) S.seen['n' + P.hash(normBody(t.sms))] = t.date; });
    S.v = DATA_VERSION;
    save();
  }

  // ===== متكرر شهريًا (اشتراكات وفواتير) =====
  var recurringCache = null;
  function recurring() {
    if (recurringCache) return recurringCache;
    var by = {};
    S.tx.forEach(function (t) {
      if (t.type !== 'expense' || !t.mkey || t.ignored || t.cat === 'cash' || t.cat === 'transfer' || t.cat === 'groceries' || t.cat === 'food' || t.cat === 'car') return;
      (by[t.mkey] = by[t.mkey] || []).push(t);
    });
    var res = {};
    Object.keys(by).forEach(function (k) {
      var l = by[k].sort(function (a, b) { return a.date - b.date; });
      var months = {}; l.forEach(function (t) { months[periodKey(t.date)] = t; });
      var mk = Object.keys(months);
      if (mk.length < 2) return;
      var amts = mk.map(function (m) { return months[m].amount; });
      var avg = amts.reduce(function (a, b) { return a + b; }, 0) / amts.length;
      if (!amts.every(function (a) { return Math.abs(a - avg) <= avg * 0.2 + 1; })) return;
      var last = l[l.length - 1];
      res[k] = { mkey: k, merchant: last.store || last.merchant, avg: avg, count: mk.length, last: last.date, next: new Date(last.date).setMonth(new Date(last.date).getMonth() + 1), cat: last.cat };
    });
    recurringCache = res; return res;
  }
  function invalidate() { recurringCache = null; }

  // ===== إضافة عملية =====
  function addTx(tx, opts) {
    tx.id = tx.id || uid();
    applyStore(tx);
    if (!tx.cat) tx.cat = categorize(tx);
    markDup(tx);
    S.tx.push(tx); invalidate();
    if (!(opts && opts.noSave)) save();
    return tx;
  }

  function normBody(b) { return P.normalize(b || '').replace(/\s+/g, ' ').trim(); }

  function smsToTx(sms) {
    var body = sms.body || '', date = +sms.date || Date.now();
    var nb = normBody(body);
    var h = 'n' + P.hash(nb);
    // نفس نص الرسالة خلال 10 دقائق = نفس الرسالة (جت من المستقبِل ومن صندوق الوارد)
    if (S.seen[h] && Math.abs(S.seen[h] - date) < 10 * 60000) return { skipped: 'seen' };
    var r = P.parse(body, sms.address);
    if (!r) return { skipped: 'notfin' };
    S.seen[h] = date;
    var tx = {
      type: r.type, amount: r.amount, merchant: r.merchant, kind: r.kind, card: r.card, bank: r.bank, channel: r.channel,
      originalAmount: r.originalAmount, originalCurrency: r.originalCurrency, fxEstimated: r.fxEstimated,
      date: date, source: 'sms', sms: body, sender: sms.address || '', note: ''
    };
    return { tx: addTx(tx, { noSave: true }) };
  }

  function ingest(list, silent) {
    var added = 0, dupsOut = 0, dupsFlag = 0;
    (list || []).slice().sort(function (a, b) { return a.date - b.date; }).forEach(function (s) {
      var r = smsToTx(s);
      if (r.tx) { if (r.tx.autoDup) dupsOut++; else { added++; if (r.tx.dup) dupsFlag++; } }
    });
    S.settings.lastSync = Date.now();
    save();
    if (!silent || added || dupsOut) {
      var m = added ? 'تمت إضافة ' + added + ' عملية' : 'لا توجد عمليات جديدة';
      if (dupsOut) m += ' — واستبعاد ' + dupsOut + ' مكررة';
      if (dupsFlag) m += ' — ' + dupsFlag + ' تحتاج مراجعة';
      toast(m);
    }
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
    // أقل حاجة: من بداية الشهر الحالي، عشان حساب الشهر يبقى كامل
    var monthStart = periodRange(periodKey(Date.now()))[0];
    var since = days ? Date.now() - days * 864e5 : (S.settings.lastSync ? S.settings.lastSync - 3 * 864e5 : monthStart);
    since = Math.min(since, monthStart);
    var btn = $('#syncBtn'); btn.classList.add('spin');
    setTimeout(function () {
      try {
        pullPending(true);
        ingest(JSON.parse(A.readInbox(since) || '[]'), false);
      } catch (e) { toast('خطأ في قراءة الرسائل: ' + e.message); }
      btn.classList.remove('spin');
    }, 50);
  }

  // ===== العرض =====
  function render() {
    invalidate();
    $('#monthLabel').innerHTML = monthName(ui.month) + '<small>' + periodLabel(ui.month) + '</small>';
    document.querySelectorAll('nav.bottom button').forEach(function (b) { b.classList.toggle('active', b.dataset.tab === ui.tab); });
    var v = $('#view');
    v.innerHTML = ({ home: viewHome, tx: viewTx, stores: viewStores, reports: viewReports, more: viewMore })[ui.tab]();
    bindView();
  }

  function txRow(t) {
    var c = cat(t.cat), rec = recurring()[t.mkey];
    var badges = '';
    if (t.autoDup) badges += '<span class="badge b-dup">مكررة — مستبعدة</span>';
    else if (t.ignored) badges += '<span class="badge b-dup">مستبعدة</span>';
    else if (t.dup) badges += '<span class="badge b-dup">مكررة؟</span>';
    if (rec && t.type === 'expense' && !t.ignored) badges += '<span class="badge b-rec">شهرية</span>';
    var sub = [timeOf(t.date), c.n, t.card ? '•' + t.card : '', t.bank || ''].filter(Boolean).join(' · ');
    return '<div class="tx" data-id="' + t.id + '"><div class="ic" style="background:' + c.c + '1f">' + c.i + '</div>' +
      '<div class="mid"><b>' + esc(t.store || t.merchant || c.n) + badges + '</b><small>' + esc(sub) + '</small></div>' +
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

  function storeBreakdown(list) {
    var by = {};
    list.forEach(function (x) {
      if (x.type !== 'expense' || !counted(x)) return;
      var k = x.mkey || ('_' + (x.store || x.kind || 'غير معروف'));
      var o = by[k] = by[k] || { key: x.mkey, n: x.store || x.merchant || x.kind || 'غير معروف', v: 0, c: 0, cat: x.cat, last: 0 };
      o.v += x.amount; o.c++; if (x.date > o.last) { o.last = x.date; o.cat = x.cat; }
    });
    return Object.keys(by).map(function (k) { return by[k]; });
  }

  function viewHome() {
    var list = monthTx(ui.month), t = totals(list), prev = totals(monthTx(shiftMonth(ui.month, -1)));
    var h = '';
    var flagged = list.filter(function (x) { return x.dup && !x.ignored; });
    var autoOut = list.filter(function (x) { return x.autoDup; });
    if (!S.tx.length) {
      h += '<div class="alert info"><span>📩</span><div><b>ابدأ بقراءة رسائل البنك</b><br>هيقرأ كل رسائل البنك من بداية الشهر ويحسب مصروفاتك.</div><button data-act="sync90">ابدأ</button></div>';
    }
    if (flagged.length) h += '<div class="alert"><span>⚠️</span><div><b>' + flagged.length + ' عملية محتمل تكرارها</b><br>راجعها عشان الحساب يكون دقيق.</div><button data-act="showDups">راجع</button></div>';
    if (autoOut.length) h += '<div class="alert info"><span>🧹</span><div>تم استبعاد <b>' + autoOut.length + '</b> عملية مكررة تلقائيًا (<b class="num">' + fmt(autoOut.reduce(function (a, x) { return a + x.amount; }, 0)) + '</b> ر.س)</div><button data-act="showAutoDups">عرض</button></div>';
    var diff = prev.exp ? ((t.exp - prev.exp) / prev.exp * 100) : 0;
    h += '<div class="card hero"><div class="lbl">صافي الشهر · ' + periodLabel(ui.month) + '</div><div class="big">' + (t.net < 0 ? '−' : '') + money(Math.abs(t.net)) + '</div>' +
      '<div class="row"><div class="pill"><small>⬇ الدخل</small><b class="up">' + money(t.inc, 0) + '</b></div>' +
      '<div class="pill"><small>⬆ المصروف</small><b class="down">' + money(t.exp, 0) + '</b></div></div>' +
      (prev.exp ? '<div class="lbl" style="margin-top:10px">مصروفك ' + (diff >= 0 ? 'أعلى' : 'أقل') + ' بنسبة <b class="num">' + Math.abs(diff).toFixed(0) + '%</b> عن الشهر الماضي</div>' : '') + '</div>';

    var bd = catBreakdown(list), byK = {}; bd.forEach(function (b) { byK[b.k] = b.v; });
    Object.keys(S.budgets).filter(function (k) { return S.budgets[k] > 0 && (byK[k] || 0) >= S.budgets[k] * 0.85; }).forEach(function (k) {
      var pct = (byK[k] || 0) / S.budgets[k] * 100;
      h += '<div class="alert"><span>' + cat(k).i + '</span><div><b>' + cat(k).n + '</b>: صرفت <b class="num">' + pct.toFixed(0) + '%</b> من الميزانية' + (pct > 100 ? ' (تجاوزتها)' : '') + '</div></div>';
    });

    var top = bd.slice(0, 6), rest = bd.slice(6).reduce(function (a, b) { return a + b.v; }, 0);
    if (rest) top.push({ k: 'rest', v: rest, c: '#C9C1D4', n: 'باقي الفئات' });
    h += '<div class="card"><h3>المصروف حسب الفئة <a class="link" data-go="reports">التفاصيل</a></h3>';
    h += bd.length ? '<div class="donut-wrap">' + donut(top, t.exp) + '<div class="legend">' + top.map(function (p) {
      return '<div' + (p.k !== 'rest' ? ' data-catf="' + p.k + '"' : '') + '><i style="background:' + p.c + '"></i><span>' + p.n + '</span><b class="num">' + fmt(p.v, 0) + '</b></div>';
    }).join('') + '</div></div>' : '<div class="empty"><span class="e">🧾</span>لا توجد مصروفات في هذا الشهر</div>';
    h += '</div>';

    var stores = storeBreakdown(list).sort(function (a, b) { return b.v - a.v; }).slice(0, 5);
    if (stores.length) h += '<div class="card"><h3>أكثر المتاجر صرفًا <a class="link" data-go="stores">كل المتاجر</a></h3>' + stores.map(storeRow).join('') + '</div>';

    h += '<div class="card"><h3>آخر العمليات <a class="link" data-go="tx">عرض الكل</a></h3>' +
      (list.length ? list.slice(0, 6).map(txRow).join('') : '<div class="empty">لا توجد عمليات</div>') + '</div>';

    var rec = Object.values(recurring()).filter(function (r) { return r.next > Date.now() && r.next - Date.now() < 10 * 864e5; });
    if (rec.length) h += '<div class="card"><h3>دفعات متوقعة قريبًا <small>اشتراكات وفواتير شهرية</small></h3>' + rec.map(function (r) {
      return '<div class="kv"><b>' + cat(r.cat).i + ' ' + esc(r.merchant) + '</b><span>' + dayLabel(r.next) + ' · <b class="num">~' + fmt(r.avg, 0) + '</b></span></div>';
    }).join('') + '</div>';
    return h;
  }

  function storeRow(s) {
    var c = cat(s.cat);
    return '<div class="tx" data-store="' + esc(s.key || '') + '" data-storen="' + esc(s.n) + '"><div class="ic" style="background:' + c.c + '1f">' + c.i + '</div>' +
      '<div class="mid"><b>' + esc(s.n) + '</b><small>' + c.n + ' · ' + s.c + ' عملية · آخر مرة ' + dayLabel(s.last) + '</small></div>' +
      '<div class="amt out"><span class="num">' + fmt(s.v) + '</span></div></div>';
  }

  function filteredTx() {
    var q = P.normalize(ui.q.trim()).toLowerCase();
    var all = ui.filter === 'dups' || ui.filter === 'autodups';
    var base = all ? S.tx.slice() : monthTx(ui.month);
    return base.filter(function (t) {
      if (ui.filter === 'expense' && t.type !== 'expense') return false;
      if (ui.filter === 'income' && t.type !== 'income') return false;
      if (ui.filter === 'dups' && !(t.dup && !t.ignored)) return false;
      if (ui.filter === 'autodups' && !t.autoDup) return false;
      if (ui.filter === 'sms' && t.source !== 'sms') return false;
      if (ui.filter === 'manual' && t.source === 'sms') return false;
      if (ui.filter === 'rec' && !(recurring()[t.mkey] && t.type === 'expense')) return false;
      if (ui.filter.indexOf('cat:') === 0 && t.cat !== ui.filter.slice(4)) return false;
      if (q) {
        var hay = P.normalize([t.store, t.merchant, cat(t.cat).n, t.note, t.card, t.bank, String(t.amount)].join(' ')).toLowerCase();
        if (hay.indexOf(q) < 0) return false;
      }
      return true;
    }).sort(function (a, b) { return b.date - a.date; });
  }

  function viewTx() {
    var f = [['all', 'الكل'], ['expense', 'مصروفات'], ['income', 'دخل'], ['dups', 'مكررة؟'], ['autodups', 'مستبعدة تلقائيًا'], ['rec', 'شهرية'], ['sms', 'من الرسائل'], ['manual', 'يدوية']];
    if (ui.filter.indexOf('cat:') === 0) f.unshift([ui.filter, cat(ui.filter.slice(4)).n]);
    var h = '<input class="search" id="q" placeholder="ابحث بالمتجر، المبلغ، الكارت..." value="' + esc(ui.q) + '">' +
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

  function viewStores() {
    var list = monthTx(ui.month), stores = storeBreakdown(list), t = totals(list);
    var q = P.normalize(ui.q.trim()).toLowerCase();
    if (q) stores = stores.filter(function (s) { return P.normalize(s.n + ' ' + cat(s.cat).n).toLowerCase().indexOf(q) >= 0; });
    stores.sort(ui.storeSort === 'count' ? function (a, b) { return b.c - a.c; } : ui.storeSort === 'recent' ? function (a, b) { return b.last - a.last; } : function (a, b) { return b.v - a.v; });
    var h = '<input class="search" id="q" placeholder="ابحث عن متجر أو فئة..." value="' + esc(ui.q) + '">' +
      '<div class="chips">' + [['amount', 'الأعلى صرفًا'], ['count', 'الأكثر زيارة'], ['recent', 'الأحدث']].map(function (x) { return '<button class="chip' + (ui.storeSort === x[0] ? ' on' : '') + '" data-sort="' + x[0] + '">' + x[1] + '</button>'; }).join('') + '</div>' +
      '<div class="muted" style="margin:0 4px 6px">' + stores.length + ' متجر · إجمالي المصروف <b class="num">' + fmt(t.exp) + '</b> ر.س</div>';
    if (!stores.length) return h + '<div class="card empty"><span class="e">🏪</span>لا توجد مصروفات في هذا الشهر</div>';
    // تجميع حسب الفئة
    var byCat = {};
    stores.forEach(function (s) { (byCat[s.cat] = byCat[s.cat] || []).push(s); });
    if (ui.storeSort === 'amount' && !q) {
      Object.keys(byCat).map(function (k) { return { k: k, l: byCat[k], v: byCat[k].reduce(function (a, s) { return a + s.v; }, 0) }; })
        .sort(function (a, b) { return b.v - a.v; }).forEach(function (g) {
          h += '<div class="day-h"><span>' + cat(g.k).i + ' ' + cat(g.k).n + '</span><span class="num">' + fmt(g.v) + '</span></div><div class="card" style="padding:4px 12px">' + g.l.map(storeRow).join('') + '</div>';
        });
    } else h += '<div class="card" style="padding:4px 12px">' + stores.map(storeRow).join('') + '</div>';
    return h;
  }

  function viewReports() {
    var h = '';
    var ms = []; for (var i = 5; i >= 0; i--) ms.push(shiftMonth(ui.month, -i));
    var data = ms.map(function (m) { return totals(monthTx(m)); });
    var mx = Math.max.apply(null, data.map(function (d) { return Math.max(d.inc, d.exp); }).concat([1]));
    h += '<div class="card"><h3>الدخل والمصروف <small>آخر 6 شهور</small></h3><div class="bars">' + data.map(function (d, i) {
      return '<div class="col"><div class="pair"><div class="b bi" style="height:' + (d.inc / mx * 100) + '%"></div><div class="b bo" style="height:' + (d.exp / mx * 100) + '%"></div></div><small>' + monthName(ms[i]).split(' ')[0].slice(0, 5) + '</small></div>';
    }).join('') + '</div><div class="keys"><span><i style="background:var(--in)"></i>دخل</span><span><i style="background:var(--o)"></i>مصروف</span></div></div>';

    var list = monthTx(ui.month), t = totals(list), bd = catBreakdown(list);
    var r = periodRange(ui.month), dim = Math.round((r[1] - r[0]) / 864e5);
    var isCur = ui.month === periodKey(Date.now());
    var days = isCur ? Math.max(1, Math.ceil((Date.now() - r[0]) / 864e5)) : dim;
    h += '<div class="card"><h3>ملخص الشهر <small>' + periodLabel(ui.month) + '</small></h3><div class="stat-grid">' +
      '<div class="stat"><small>متوسط الصرف اليومي</small><b>' + money(t.exp / days) + '</b></div>' +
      '<div class="stat"><small>' + (isCur ? 'المتوقع لنهاية الشهر' : 'عدد العمليات') + '</small><b>' + (isCur ? money(t.exp / days * dim, 0) : '<span class="num">' + list.length + '</span>') + '</b></div>' +
      '<div class="stat"><small>نسبة الادخار</small><b class="num">' + (t.inc ? Math.max(0, t.net / t.inc * 100).toFixed(0) : 0) + '%</b></div>' +
      '<div class="stat"><small>أكبر عملية</small><b>' + money(Math.max.apply(null, list.filter(function (x) { return x.type === 'expense' && counted(x); }).map(function (x) { return x.amount; }).concat([0])), 0) + '</b></div>' +
      '</div></div>';

    h += '<div class="card"><h3>حسب الفئة <small>اضغط على الفئة لعرض عملياتها</small></h3>' + (bd.length ? bd.map(function (b) {
      var lim = S.budgets[b.k], pct = lim ? b.v / lim * 100 : b.v / t.exp * 100;
      return '<div class="budget" data-cat="' + b.k + '"><div class="r"><b>' + b.i + ' ' + b.n + '</b><span><b class="num">' + fmt(b.v) + '</b>' + (lim ? ' <small>/ <span class="num">' + fmt(lim, 0) + '</span></small>' : ' <small class="num">' + (b.v / t.exp * 100).toFixed(0) + '%</small>') + '</span></div>' +
        '<div class="prog"><div class="' + (lim ? (pct > 100 ? 'over' : pct > 85 ? 'warn' : '') : '') + '" style="width:' + Math.min(100, pct) + '%;' + (lim ? '' : 'background:' + b.c) + '"></div></div></div>';
    }).join('') : '<div class="empty">لا توجد بيانات</div>') + '</div>';

    var rec = Object.values(recurring()).sort(function (a, b) { return b.avg - a.avg; });
    if (rec.length) {
      var sum = rec.reduce(function (a, r) { return a + r.avg; }, 0);
      h += '<div class="card"><h3>المدفوعات الشهرية المتكررة <small>~<span class="num">' + fmt(sum, 0) + '</span> شهريًا</small></h3>' + rec.map(function (r) {
        return '<div class="kv"><b>' + cat(r.cat).i + ' ' + esc(r.merchant) + ' <small class="muted">' + r.count + ' شهور</small></b><span class="num">~' + fmt(r.avg) + '</span></div>';
      }).join('') + '</div>';
    }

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
      ['cats', '🗂️', 'الفئات', Object.keys(S.customCats).length + ' فئة خاصة · ' + S.kwRules.length + ' قاعدة بالكلمات'],
      ['budgets', '🎯', 'الميزانيات الشهرية', 'حدد سقف لكل فئة وخلي التطبيق ينبهك'],
      ['period', '📅', 'بداية الشهر', 'يوم ' + S.settings.startDay + ' من كل شهر'],
      ['smsset', '📩', 'رسائل البنك', 'صلاحية الرسائل: ' + perm],
      ['rules', '🏷️', 'فئات المتاجر المحفوظة', Object.keys(S.rules).length + ' متجر'],
      ['test', '🧪', 'جرّب رسالة بنك', 'الصق رسالة وشوف التطبيق هيفهمها إزاي'],
      ['backup', '💾', 'نسخة احتياطية', 'تصدير واستيراد بياناتك (JSON)'],
      ['csv', '📊', 'تصدير Excel (CSV)', 'كل عمليات الشهر المعروض'],
      ['about', 'ℹ️', 'عن التطبيق', 'محفظتي — الإصدار 1.1']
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
    return '<div class="cat-grid">' + ks.map(function (k) { return '<button type="button" data-cat="' + k + '" class="' + (k === sel ? 'on' : '') + '"><span>' + CATS[k].i + '</span>' + esc(CATS[k].n) + '</button>'; }).join('') +
      (type === 'income' ? '' : '<button type="button" data-newcat="1"><span>➕</span>فئة جديدة</button>') + '</div>';
  }
  function bindCatPicker(s, onPick) {
    s.querySelectorAll('.cat-grid button[data-cat]').forEach(function (b) {
      b.onclick = function () { s.querySelectorAll('.cat-grid button').forEach(function (x) { x.classList.toggle('on', x === b); }); onPick(b.dataset.cat); };
    });
    var nb = s.querySelector('[data-newcat]');
    if (nb) nb.onclick = function () {
      var name = prompt('اسم الفئة الجديدة (مثال: مصاريف الأولاد، الحلاق، العيدية)');
      if (!name || !name.trim()) return;
      var k = newCat(name.trim());
      var grid = nb.parentNode; grid.outerHTML = catPicker('expense', k);
      bindCatPicker(s, onPick); onPick(k);
    };
  }
  function newCat(name, icon) {
    var k = 'c_' + uid();
    var n = Object.keys(S.customCats).length;
    S.customCats[k] = { n: name, i: icon || EMOJIS[(n + 10) % EMOJIS.length], c: COLORS[n % COLORS.length], custom: 1 };
    rebuildCats(); save();
    return k;
  }

  function toLocalInput(t) { var d = new Date(t); d.setMinutes(d.getMinutes() - d.getTimezoneOffset()); return d.toISOString().slice(0, 16); }

  function setStoreCategory(mkey, type, c) {
    S.rules[mkey] = c;
    S.tx.forEach(function (o) { if (o.mkey === mkey && o.type === type) { o.cat = c; o.userCat = true; } });
  }

  function txForm(tx) {
    var isNew = !tx;
    tx = tx || { type: 'expense', amount: '', merchant: '', cat: 'food', date: Date.now(), note: '', source: 'manual' };
    var h = '<h2>' + (isNew ? 'إضافة عملية' : 'تفاصيل العملية') + '</h2>';
    var o = tx.dup ? S.tx.filter(function (x) { return x.id === tx.dup; })[0] : null;
    if (tx.autoDup) {
      h += '<div class="alert info"><span>🧹</span><div><b>استُبعدت تلقائيًا لأنها مكررة</b><br>' + (o ? 'نفس عملية ' + esc(o.store || o.merchant) + ' بنفس المبلغ ' + dayLabel(o.date) + ' ' + timeOf(o.date) : '') + '</div></div>' +
        '<button class="btn ghost" data-x="notdup" style="margin-bottom:12px">دي عملية حقيقية — احسبها</button>';
    } else if (tx.dup && !tx.ignored) {
      h += '<div class="alert"><span>⚠️</span><div><b>محتمل تكون مكررة</b><br>' + (o ? 'تشبه عملية ' + esc(o.store || o.merchant) + ' بنفس المبلغ ' + dayLabel(o.date) + ' ' + timeOf(o.date) : '') + '</div></div>' +
        '<div class="btn-row" style="margin-bottom:12px"><button class="btn o" data-x="ignore">مكررة — استبعدها</button><button class="btn ghost" data-x="notdup">ليست مكررة</button></div>';
    } else if (tx.ignored) h += '<div class="alert info"><span>🚫</span><div>العملية مستبعدة من الحسابات</div><button data-x="restore">استرجاع</button></div>';
    h += '<div class="seg"><button data-type="expense" class="' + (tx.type === 'expense' ? 'on out' : '') + '">مصروف</button><button data-type="income" class="' + (tx.type === 'income' ? 'on in' : '') + '">دخل</button></div>' +
      '<div class="field"><input class="amount-in" id="fAmt" type="number" inputmode="decimal" step="0.01" placeholder="0.00" value="' + (tx.amount || '') + '"></div>' +
      '<div class="field"><label>المتجر / الجهة</label><input id="fMer" value="' + esc(isNew ? '' : (tx.store || tx.merchant)) + '" placeholder="مثال: بنده، الدريس، صاحب الشقة"></div>' +
      '<div class="field"><label>الفئة</label><div id="fCats">' + catPicker(tx.type, tx.cat) + '</div></div>' +
      (!isNew ? '<label class="chk"><input type="checkbox" id="fRule" checked> طبّق الفئة على كل عمليات «' + esc(tx.store || tx.merchant || '') + '» (الحالية والجاية)</label>' : '') +
      '<div class="field"><label>التاريخ والوقت</label><input id="fDate" type="datetime-local" value="' + toLocalInput(tx.date) + '"></div>' +
      '<div class="field"><label>ملاحظة</label><input id="fNote" value="' + esc(tx.note) + '" placeholder="اختياري"></div>';
    if (!isNew && tx.source === 'sms') {
      h += (tx.merchant && tx.merchant !== tx.store ? '<div class="kv"><span>الاسم في رسالة البنك</span><b>' + esc(tx.merchant) + '</b></div>' : '') +
        '<div class="kv"><span>البنك</span><b>' + esc(tx.bank || tx.sender) + '</b></div>' +
        (tx.card ? '<div class="kv"><span>الكارت / الحساب</span><b class="num">•' + esc(tx.card) + '</b></div>' : '') +
        (tx.channel ? '<div class="kv"><span>طريقة الدفع</span><b>' + esc(tx.channel) + '</b></div>' : '') +
        (tx.originalCurrency ? '<div class="kv"><span>المبلغ الأصلي</span><b class="num">' + fmt(tx.originalAmount) + ' ' + tx.originalCurrency + (tx.fxEstimated ? ' (تحويل تقريبي)' : '') + '</b></div>' : '') +
        '<div class="field" style="margin-top:12px"><label>نص رسالة البنك</label><div class="sms-box">' + esc(tx.sms) + '</div></div>';
    }
    h += '<button class="btn" data-x="save">' + (isNew ? 'إضافة' : 'حفظ التعديلات') + '</button>' + (isNew ? '' : '<button class="btn red" data-x="del">حذف العملية</button>');
    openSheet(h, function (s) {
      var type = tx.type, selCat = tx.cat;
      function setCat(k) { selCat = k; }
      s.querySelectorAll('.seg button').forEach(function (b) {
        b.onclick = function () {
          type = b.dataset.type;
          s.querySelectorAll('.seg button').forEach(function (x) { x.className = x === b ? 'on ' + (type === 'income' ? 'in' : 'out') : ''; });
          selCat = type === 'income' ? (CATS[selCat] && CATS[selCat].inc ? selCat : 'other_income') : (CATS[selCat] && !CATS[selCat].inc ? selCat : 'other');
          $('#fCats', s).innerHTML = catPicker(type, selCat); bindCatPicker(s, setCat);
        };
      });
      bindCatPicker(s, setCat);
      // اقتراح الفئة تلقائيًا وانت بتكتب اسم المتجر
      if (isNew) {
        $('#fMer', s).oninput = function () {
          var st = storeOf(this.value), c = st.key && S.rules[st.key] ? S.rules[st.key] : categorize({ type: type, merchant: this.value, store: st.name });
          if (c && c !== 'other' && CATS[c] && !!CATS[c].inc === (type === 'income')) {
            selCat = c; s.querySelectorAll('.cat-grid button[data-cat]').forEach(function (x) { x.classList.toggle('on', x.dataset.cat === c); });
          }
        };
        setTimeout(function () { $('#fAmt', s).focus(); }, 300);
      }
      s.querySelectorAll('[data-x]').forEach(function (b) {
        b.onclick = function () {
          var x = b.dataset.x;
          if (x === 'save') {
            var amt = parseFloat(P.normalize($('#fAmt', s).value));
            if (!(amt > 0)) { toast('اكتب المبلغ'); return; }
            var d = new Date($('#fDate', s).value).getTime() || Date.now();
            var mer = $('#fMer', s).value.trim();
            var data = { type: type, amount: +amt.toFixed(2), cat: selCat, date: d, note: $('#fNote', s).value.trim() };
            if (isNew) {
              data.merchant = mer; data.source = 'manual'; data.userCat = true;
              var nt = addTx(data); toast(nt.dup ? 'اتضافت — وفي عملية شبهها من رسائل البنك، راجعها' : 'تمت الإضافة'); ui.month = periodKey(d);
            } else {
              var oldStore = tx.store || tx.merchant;
              Object.keys(data).forEach(function (k) { tx[k] = data[k]; });
              if (mer && mer !== oldStore) {
                // تغيير اسم المتجر = اسم مختصر لكل عملياته
                if (tx.mkey) { S.aliases[tx.mkey] = mer; S.tx.forEach(function (o) { if (o.mkey === tx.mkey) o.store = mer; }); }
                else { tx.merchant = mer; applyStore(tx); }
              }
              tx.userCat = true;
              var rule = $('#fRule', s);
              if (rule && rule.checked && tx.mkey) setStoreCategory(tx.mkey, tx.type, selCat);
              save(); toast('تم الحفظ');
            }
          } else if (x === 'del') {
            if (!confirm('حذف العملية نهائيًا؟')) return;
            S.tx = S.tx.filter(function (o) { return o.id !== tx.id; });
            S.tx.forEach(function (o) { if (o.dup === tx.id) { delete o.dup; if (o.autoDup) { delete o.autoDup; delete o.ignored; } } });
            save(); toast('تم الحذف');
          } else if (x === 'ignore') { tx.ignored = true; save(); toast('تم استبعادها من الحسابات'); }
          else if (x === 'notdup') { delete tx.dup; delete tx.ignored; delete tx.autoDup; tx.notDup = true; save(); toast('تمام، اتحسبت كعملية مستقلة'); }
          else if (x === 'restore') { delete tx.ignored; delete tx.dup; delete tx.autoDup; tx.notDup = true; save(); toast('تم الاسترجاع'); }
          closeSheet(); render();
        };
      });
    });
  }

  // ===== تفاصيل متجر =====
  function storeSheet(key, name) {
    var all = S.tx.filter(function (t) { return key ? t.mkey === key : (t.store === name && !t.mkey); }).sort(function (a, b) { return b.date - a.date; });
    var exp = all.filter(function (t) { return t.type === 'expense' && counted(t); });
    var cur = monthTx(ui.month).filter(function (t) { return all.indexOf(t) >= 0; });
    var ct = totals(cur), tot = exp.reduce(function (a, t) { return a + t.amount; }, 0);
    var c = all.length ? all[0].cat : 'other';
    var ms = []; for (var i = 5; i >= 0; i--) ms.push(shiftMonth(ui.month, -i));
    var mv = ms.map(function (m) { var r = periodRange(m); return exp.filter(function (t) { return t.date >= r[0] && t.date < r[1]; }).reduce(function (a, t) { return a + t.amount; }, 0); });
    var mx = Math.max.apply(null, mv.concat([1]));
    var h = '<h2>' + cat(c).i + ' ' + esc(name) + '</h2>' +
      '<div class="stat-grid" style="margin-bottom:12px"><div class="stat"><small>صرفت هذا الشهر</small><b>' + money(ct.exp) + '</b></div><div class="stat"><small>عدد مرات الشراء</small><b class="num">' + cur.filter(function (t) { return t.type === 'expense' && counted(t); }).length + '</b></div>' +
      '<div class="stat"><small>متوسط العملية</small><b>' + money(exp.length ? tot / exp.length : 0) + '</b></div><div class="stat"><small>إجمالي كل الشهور</small><b>' + money(tot, 0) + '</b></div></div>' +
      '<div class="card" style="box-shadow:none;background:#FBF9FD"><h3>آخر 6 شهور</h3><div class="bars" style="height:110px">' + mv.map(function (v, i) {
        return '<div class="col"><div class="pair"><div class="b bo" style="width:60%;height:' + (v / mx * 100) + '%"></div></div><small>' + monthName(ms[i]).split(' ')[0].slice(0, 5) + '</small></div>';
      }).join('') + '</div></div>' +
      (key ? '<div class="field"><label>فئة المتجر (تتطبق على كل عملياته)</label><div id="sCats">' + catPicker('expense', c) + '</div></div>' +
        '<div class="field"><label>اسم المتجر</label><div style="display:flex;gap:8px"><input id="sName" value="' + esc(name) + '"><button class="btn ghost" id="sRen" style="width:auto;padding:0 16px">حفظ</button></div></div>' : '') +
      '<h3 style="margin:14px 0 4px;font-size:15px">العمليات</h3>' + all.slice(0, 60).map(txRow).join('');
    openSheet(h, function (s) {
      if (key) {
        bindCatPicker(s, function (k) { setStoreCategory(key, 'expense', k); save(); toast('اتغيرت فئة كل عمليات ' + name); render(); });
        $('#sRen', s).onclick = function () {
          var v = $('#sName', s).value.trim(); if (!v) return;
          S.aliases[key] = v; S.tx.forEach(function (o) { if (o.mkey === key) o.store = v; });
          save(); render(); storeSheet(key, v); toast('تم تغيير الاسم');
        };
      }
      s.querySelectorAll('.tx[data-id]').forEach(function (r) { r.onclick = function () { var t = S.tx.filter(function (x) { return x.id === r.dataset.id; })[0]; if (t) txForm(t); }; });
    });
  }

  // ===== الفئات والقواعد =====
  function catsSheet() {
    var spent = {}; catBreakdown(monthTx(ui.month)).forEach(function (b) { spent[b.k] = b.v; });
    var h = '<h2>الفئات</h2><p class="muted">التطبيق بيحدد الفئة تلقائيًا من اسم المتجر (بنده = سوبرماركت، الدريس = السيارة، Ejar = إيجار...). وتقدر تضيف فئاتك وقواعدك.</p>' +
      EXP_CATS.map(function (k) {
        return '<div class="kv"><b>' + CATS[k].i + ' ' + esc(CATS[k].n) + '</b><span><span class="num">' + fmt(spent[k] || 0, 0) + '</span>' + (CATS[k].custom ? ' <button data-delcat="' + k + '" style="color:var(--out);margin-inline-start:8px">✕</button>' : '') + '</span></div>';
      }).join('') +
      '<button class="btn o" id="addCat" style="margin-top:12px">➕ إضافة فئة جديدة</button>' +
      '<h3 style="margin:18px 0 6px;font-size:15px">قواعد بالكلمات</h3><p class="muted">مثال: أي عملية فيها اسم «أحمد المالك» → إيجار. أو «ورشة» → السيارة.</p>' +
      (S.kwRules.length ? S.kwRules.map(function (r, i) { return '<div class="kv"><b>«' + esc(r.kw) + '»</b><span>' + cat(r.cat).i + ' ' + esc(cat(r.cat).n) + ' <button data-delkw="' + i + '" style="color:var(--out);margin-inline-start:8px">✕</button></span></div>'; }).join('') : '') +
      '<div class="field" style="margin-top:10px"><label>لو اسم المتجر / المستفيد فيه كلمة</label><input id="kw" placeholder="مثال: المالك، ورشة، مدرسة"></div>' +
      '<div class="field"><label>حطها في فئة</label><select id="kwCat">' + EXP_CATS.concat(INC_CATS).map(function (k) { return '<option value="' + k + '">' + CATS[k].i + ' ' + esc(CATS[k].n) + '</option>'; }).join('') + '</select></div>' +
      '<button class="btn" id="addKw">إضافة القاعدة وتطبيقها</button>';
    openSheet(h, function (s) {
      $('#addCat', s).onclick = function () {
        var name = prompt('اسم الفئة الجديدة'); if (!name || !name.trim()) return;
        var icon = prompt('اختار رمز للفئة (إيموجي) — أو سيبه فاضي', '') || '';
        newCat(name.trim(), icon.trim() || null); catsSheet(); render();
      };
      s.querySelectorAll('[data-delcat]').forEach(function (b) {
        b.onclick = function () {
          var k = b.dataset.delcat;
          if (!confirm('حذف فئة «' + CATS[k].n + '»؟ عملياتها هترجع لتصنيفها التلقائي.')) return;
          delete S.customCats[k];
          Object.keys(S.rules).forEach(function (m) { if (S.rules[m] === k) delete S.rules[m]; });
          S.kwRules = S.kwRules.filter(function (r) { return r.cat !== k; });
          delete S.budgets[k];
          rebuildCats();
          S.tx.forEach(function (t) { if (t.cat === k) { delete t.userCat; t.cat = categorize(t); } });
          save(); catsSheet(); render();
        };
      });
      s.querySelectorAll('[data-delkw]').forEach(function (b) { b.onclick = function () { S.kwRules.splice(+b.dataset.delkw, 1); save(); catsSheet(); }; });
      $('#addKw', s).onclick = function () {
        var kw = $('#kw', s).value.trim(), c = $('#kwCat', s).value;
        if (!kw) { toast('اكتب الكلمة'); return; }
        S.kwRules.unshift({ kw: kw, cat: c });
        var n = 0, nk = P.normalize(kw).toLowerCase();
        S.tx.forEach(function (t) {
          var hay = P.normalize((t.merchant || '') + ' ' + (t.store || '') + ' ' + (t.note || '')).toLowerCase();
          if (hay.indexOf(nk) >= 0 && !!CATS[c].inc === (t.type === 'income')) { t.cat = c; n++; }
        });
        save(); render(); catsSheet(); toast('اتطبقت على ' + n + ' عملية');
      };
    });
  }

  function periodSheet() {
    var h = '<h2>بداية الشهر</h2><p class="muted">الحساب الشهري بيبدأ من اليوم ده. الافتراضي يوم 1 (من أول الشهر لآخره). لو حابب الشهر يبدأ من يوم نزول الراتب، اختار اليوم.</p>' +
      '<div class="field"><label>الشهر يبدأ يوم</label><select id="sd">' + Array.from({ length: 28 }, function (_, i) { return '<option value="' + (i + 1) + '"' + (S.settings.startDay === i + 1 ? ' selected' : '') + '>' + (i + 1) + (i === 0 ? ' (أول الشهر)' : '') + '</option>'; }).join('') + '</select></div>' +
      '<button class="btn" id="sdSave">حفظ</button>';
    openSheet(h, function (s) {
      $('#sdSave', s).onclick = function () { S.settings.startDay = +$('#sd', s).value; ui.month = periodKey(Date.now()); save(); closeSheet(); render(); toast('تم — الحساب من يوم ' + S.settings.startDay); };
    });
  }

  function budgetsSheet() {
    var spent = {}; catBreakdown(monthTx(periodKey(Date.now()))).forEach(function (b) { spent[b.k] = b.v; });
    var h = '<h2>الميزانيات الشهرية</h2><p class="muted">اكتب الحد الأقصى لكل فئة (اتركه فاضي لو مش عاوز حد).</p>' +
      EXP_CATS.map(function (k) {
        return '<div class="field" style="display:flex;align-items:center;gap:10px"><label style="flex:1;margin:0;font-size:14px;color:var(--ink)">' + CATS[k].i + ' ' + esc(CATS[k].n) + '<br><small class="muted">صرفت هذا الشهر: <span class="num">' + fmt(spent[k] || 0, 0) + '</span></small></label>' +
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
      '<div class="field"><label>استبعد العملية كمكررة لو بنفس المبلغ والمتجر خلال (دقيقة)</label><input id="dupM" type="number" value="' + S.settings.dupMinutes + '" style="direction:ltr"></div>' +
      (has ? '' : '<button class="btn o" data-x="perm">تفعيل صلاحية الرسائل</button>') +
      '<button class="btn" data-x="d0">قراءة رسائل الشهر الحالي</button>' +
      '<button class="btn ghost" data-x="d180">قراءة رسائل آخر 6 شهور</button>' +
      '<button class="btn ghost" data-x="d365">قراءة رسائل آخر سنة</button>' +
      '<p class="muted" style="margin-top:12px">🔒 الرسائل بتتقرأ وتتحلل على موبايلك فقط. رموز التحقق والإعلانات والعمليات المرفوضة بتتجاهل. نفس الرسالة مستحيل تتسجل مرتين، ولو البنك بعت رسالتين لنفس العملية، التانية بتتستبعد تلقائيًا.</p>';
    openSheet(h, function (s) {
      $('#auto', s).onchange = function () { S.settings.autoCapture = this.checked; save(); if (A && A.setAutoCapture) A.setAutoCapture(this.checked); };
      $('#dupM', s).onchange = function () { S.settings.dupMinutes = Math.max(1, +this.value || 15); save(); };
      s.querySelectorAll('[data-x]').forEach(function (b) {
        b.onclick = function () {
          var x = b.dataset.x;
          if (x === 'perm') { if (A) { window.__afterPerm = function () { smsSheet(); }; A.requestSmsPermission(); } return; }
          closeSheet();
          if (x === 'd0') syncInbox(Math.ceil((Date.now() - periodRange(periodKey(Date.now()))[0]) / 864e5) + 1);
          else syncInbox(+x.slice(1));
        };
      });
    });
  }

  function rulesSheet() {
    var ks = Object.keys(S.rules);
    var h = '<h2>فئات المتاجر المحفوظة</h2><p class="muted">لما تغيّر فئة متجر، كل عملياته الجاية بتتسجل على نفس الفئة.</p>' +
      (ks.length ? ks.map(function (k) { return '<div class="kv"><b>' + esc(S.aliases[k] || k) + '</b><span>' + cat(S.rules[k]).i + ' ' + esc(cat(S.rules[k]).n) + ' <button data-del="' + esc(k) + '" style="color:var(--out);margin-inline-start:8px">✕</button></span></div>'; }).join('') : '<div class="empty">لا توجد قواعد بعد</div>');
    openSheet(h, function (s) {
      s.querySelectorAll('[data-del]').forEach(function (b) {
        b.onclick = function () {
          var k = b.dataset.del; delete S.rules[k];
          S.tx.forEach(function (t) { if (t.mkey === k) { delete t.userCat; t.cat = categorize(t); } });
          save(); rulesSheet(); render();
        };
      });
    });
  }

  function testSheet() {
    var h = '<h2>جرّب رسالة بنك</h2><div class="field"><textarea id="tBody" rows="6" placeholder="الصق نص رسالة البنك هنا"></textarea></div><button class="btn" id="tGo">حلّل الرسالة</button><div id="tOut" style="margin-top:12px"></div>';
    openSheet(h, function (s) {
      $('#tGo', s).onclick = function () {
        var body = $('#tBody', s).value, r = P.parse(body, '');
        var out = $('#tOut', s);
        if (!r) { out.innerHTML = '<div class="alert"><span>🤔</span><div>الرسالة دي مش عملية مالية (أو صيغتها غير مدعومة). لو هي عملية فعلًا، ابعت نصها وأضيف صيغتها.</div></div>'; return; }
        var st = storeOf(r.merchant), c = categorize({ type: r.type, kind: r.kind, merchant: r.merchant, store: st.name, mkey: st.key });
        out.innerHTML = [['النوع', (r.type === 'income' ? 'دخل ⬇' : 'مصروف ⬆') + ' — ' + r.kind], ['المبلغ', fmt(r.amount) + ' ر.س' + (r.originalCurrency ? ' (' + r.originalAmount + ' ' + r.originalCurrency + ')' : '')], ['المتجر', st.name], ['الفئة', cat(c).i + ' ' + cat(c).n], ['الكارت', r.card || '—'], ['البنك', r.bank || '—'], ['الطريقة', r.channel || '—']]
          .map(function (p) { return '<div class="kv"><span>' + p[0] + '</span><b>' + esc(p[1]) + '</b></div>'; }).join('') +
          '<button class="btn o" id="tAdd" style="margin-top:12px">أضفها لعملياتي</button>';
        $('#tAdd', s).onclick = function () { ingest([{ address: 'manual-paste', body: body, date: Date.now() }]); closeSheet(); };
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
      ['rules', 'budgets', 'seen', 'aliases', 'customCats'].forEach(function (k) { Object.assign(S[k], d[k] || {}); });
      (d.kwRules || []).forEach(function (r) { if (!S.kwRules.some(function (x) { return x.kw === r.kw; })) S.kwRules.push(r); });
      rebuildCats();
      if ((d.v || 1) < DATA_VERSION) { S.v = 1; migrate(); }
      save(); closeSheet(); render(); toast('تم استيراد ' + n + ' عملية');
    } catch (e) { toast('تعذر الاستيراد: ' + e.message); }
  }
  window.onFilePicked = function (text) { if (text) restore(text); };
  $('#fileIn').onchange = function () { var f = this.files[0]; if (!f) return; var r = new FileReader(); r.onload = function () { restore(r.result); }; r.readAsText(f); this.value = ''; };

  function exportCsv() {
    var rows = [['التاريخ', 'الوقت', 'النوع', 'المبلغ', 'المتجر', 'الاسم في الرسالة', 'الفئة', 'البنك', 'الكارت', 'طريقة الدفع', 'المصدر', 'مستبعدة', 'ملاحظة']];
    monthTx(ui.month).slice().reverse().forEach(function (t) {
      var d = new Date(t.date);
      rows.push([d.getFullYear() + '-' + (d.getMonth() + 1) + '-' + d.getDate(), timeOf(t.date), t.type === 'income' ? 'دخل' : 'مصروف', t.amount, t.store || '', t.merchant || '', cat(t.cat).n, t.bank || '', t.card || '', t.channel || '', t.source === 'sms' ? 'رسالة بنك' : 'يدوي', t.autoDup ? 'مكررة' : t.ignored ? 'نعم' : '', t.note || '']);
    });
    var csv = '﻿' + rows.map(function (r) { return r.map(function (c) { c = String(c == null ? '' : c); return /[",\n]/.test(c) ? '"' + c.replace(/"/g, '""') + '"' : c; }).join(','); }).join('\r\n');
    saveFile('mahfazti-' + ui.month + '.csv', 'text/csv', csv);
  }

  // ===== الأحداث =====
  function goTab(t) { ui.tab = t; ui.q = ''; if (t !== 'tx') ui.filter = 'all'; render(); scrollTo(0, 0); }
  function bindView() {
    var v = $('#view');
    v.querySelectorAll('.tx[data-id]').forEach(function (r) { r.onclick = function () { var t = S.tx.filter(function (x) { return x.id === r.dataset.id; })[0]; if (t) txForm(t); }; });
    v.querySelectorAll('.tx[data-storen]').forEach(function (r) { r.onclick = function () { storeSheet(r.dataset.store, r.dataset.storen); }; });
    v.querySelectorAll('[data-go]').forEach(function (b) { b.onclick = function () { goTab(b.dataset.go); }; });
    v.querySelectorAll('[data-f]').forEach(function (b) { b.onclick = function () { ui.filter = b.dataset.f; render(); }; });
    v.querySelectorAll('[data-sort]').forEach(function (b) { b.onclick = function () { ui.storeSort = b.dataset.sort; render(); }; });
    v.querySelectorAll('[data-cat].budget, [data-catf]').forEach(function (b) { b.onclick = function () { ui.tab = 'tx'; ui.q = ''; ui.filter = 'cat:' + (b.dataset.cat || b.dataset.catf); render(); scrollTo(0, 0); }; });
    var q = $('#q', v);
    if (q) q.oninput = function () { ui.q = this.value; var pos = this.selectionStart; render(); var n = $('#q'); n.focus(); n.setSelectionRange(pos, pos); };
    v.querySelectorAll('[data-act]').forEach(function (b) {
      b.onclick = function () {
        var a = b.dataset.act;
        if (a === 'sync90') syncInbox(90);
        else if (a === 'showDups') { ui.tab = 'tx'; ui.filter = 'dups'; render(); }
        else if (a === 'showAutoDups') { ui.tab = 'tx'; ui.filter = 'autodups'; render(); }
        else if (a === 'wipe') { if (confirm('مسح كل العمليات والإعدادات؟ لا يمكن التراجع.') && confirm('متأكد؟ يفضّل تعمل نسخة احتياطية الأول.')) { localStorage.removeItem(KEY); S = load(); rebuildCats(); render(); toast('تم مسح البيانات'); } }
      };
    });
    v.querySelectorAll('[data-more]').forEach(function (b) {
      b.onclick = function () {
        ({ cats: catsSheet, budgets: budgetsSheet, period: periodSheet, smsset: smsSheet, rules: rulesSheet, test: testSheet, backup: backupSheet, csv: exportCsv,
          about: function () { openSheet('<h2>محفظتي 1.1</h2><p>تطبيق إدارة مالية شخصية بيقرأ رسائل البنوك السعودية ويسجّل مصروفاتك ودخلك تلقائيًا، ويجمّعها حسب المتجر والفئة، ويستبعد المكرر.</p><p class="muted">البنوك المدعومة: الراجحي، الأهلي، الرياض، الإنماء، ساب، البلاد، الفرنسي، العربي، الجزيرة، الاستثمار، STC Bank، urpay، D360 وغيرها.</p><p class="muted">كل البيانات محفوظة على جهازك فقط.</p>'); } })[b.dataset.more]();
      };
    });
  }

  document.querySelectorAll('nav.bottom button').forEach(function (b) {
    b.onclick = function () { if (b.dataset.tab === 'add') { txForm(null); return; } goTab(b.dataset.tab); };
  });
  $('#prevMonth').onclick = function () { ui.month = shiftMonth(ui.month, -1); render(); };
  $('#nextMonth').onclick = function () { ui.month = shiftMonth(ui.month, 1); render(); };
  $('#syncBtn').onclick = function () { syncInbox(0); };
  $('#moreBtn').onclick = function () { goTab('more'); };
  $('#sheetBg').onclick = closeSheet;

  // ===== استدعاءات من الأندرويد =====
  window.handleBack = function () {
    if (ui.sheetOpen) { closeSheet(); return true; }
    if (ui.tab !== 'home') { goTab('home'); return true; }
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
      ['AlRajhiBank', 'شراء عبر نقاط البيع\nبطاقة: 4567;مدى-أبل باي\nمبلغ: SAR 312.40\nلدى: PANDA RETAIL CO 0123', -5],
      ['AlRajhiBank', 'شراء عبر نقاط البيع\nبطاقة: 4567;مدى-أبل باي\nمبلغ: SAR 312.40\nلدى: PANDA RETAIL CO 0123 ', -5],
      ['AlRajhiBank', 'شراء عبر نقاط البيع\nبطاقة: 4567;مدى\nمبلغ: SAR 96.15\nلدى: HYPER PANDA OLAYA', -2],
      ['SNB-AlAhli', 'شراء\nعبر:*8812\nبـ:23.00 SAR\nمن:STARBUCKS OLAYA', -4],
      ['AlRajhiBank', 'سداد فاتورة\nالمفوتر: STC\nالمبلغ: 230.00 SAR', -4],
      ['AlRajhiBank', 'حوالة صادرة\nمبلغ: SAR 3,500.00\nالى: EJAR RENT PAYMENT', -6],
      ['AlRajhiBank', 'شراء إنترنت\nبطاقة: 4567;فيزا\nمبلغ: USD 15.49\nلدى: NETFLIX.COM', -3],
      ['SAB', 'POS Purchase\nCard: **9921\nAmount: SAR 150.00\nMerchant: ALDREES PETROL 45', -2],
      ['SAB', 'POS Purchase\nCard: **9921\nAmount: SAR 120.00\nMerchant: ALDREES PETROL 12', -1],
      ['AlRajhiBank', 'شراء عبر نقاط البيع\nبطاقة: 4567;مدى\nمبلغ: SAR 86.75\nلدى: AL NAHDI PHARMACY', -1],
      ['AlRajhiBank', 'شراء إنترنت\nبطاقة: 4567;مدى\nمبلغ: SAR 64.00\nلدى: HUNGERSTATION', 0],
      ['AlRajhiBank', 'شراء إنترنت\nبطاقة: 4567;فيزا\nمبلغ: USD 15.49\nلدى: NETFLIX.COM', -33],
      ['AlRajhiBank', 'شراء عبر نقاط البيع\nبطاقة: 4567;مدى\nمبلغ: SAR 1,240.00\nلدى: JARIR BOOKSTORE', -36],
      ['AlRajhiBank', 'إيداع راتب\nالمبلغ: 14,500.00 SAR', -36]
    ].map(function (d, i) { return { address: d[0], body: d[1], date: now + d[2] * D - i * 2e5 }; });
    ingest(demo);
  };

  render();
  if (A) {
    if (A.setAutoCapture) A.setAutoCapture(!!S.settings.autoCapture);
    pullPending(true);
  }
})();
