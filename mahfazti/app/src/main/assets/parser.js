/* محفظتي — محلل رسائل البنوك السعودية
 * يحوّل نص رسالة SMS إلى عملية مالية {type, amount, currency, merchant, card, kind}
 * أو null لو الرسالة مش عملية مالية (OTP، إعلان، تنبيه رصيد فقط...)
 */
(function (root) {
  'use strict';

  var AR_DIGITS = { '٠': '0', '١': '1', '٢': '2', '٣': '3', '٤': '4', '٥': '5', '٦': '6', '٧': '7', '٨': '8', '٩': '9', '٫': '.', '٬': ',', '۰': '0', '۱': '1', '۲': '2', '۳': '3', '۴': '4', '۵': '5', '۶': '6', '۷': '7', '۸': '8', '۹': '9' };

  function normalize(s) {
    return String(s || '')
      .replace(/[٠-٩۰-۹٫٬]/g, function (c) { return AR_DIGITS[c]; })
      .replace(/[‏‎‪-‮ـ]/g, '')
      .replace(/\r/g, '')
      .replace(/[أإآ]/g, 'ا')
      .replace(/ى(?=\s|$)/g, 'ي');
  }

  // أسعار تقريبية للتحويل للريال (للعمليات بعملة أجنبية بدون مبلغ بالريال في الرسالة)
  var FX = { SAR: 1, USD: 3.75, EUR: 4.05, GBP: 4.75, AED: 1.02, EGP: 0.077, KWD: 12.2, QAR: 1.03, BHD: 9.95, OMR: 9.74, JOD: 5.29, TRY: 0.11, INR: 0.044, PKR: 0.0135, CNY: 0.52 };

  var CUR = '(SAR|SR|S\\.R|ر\\.س|رس|ريال|ريالا|USD|US\\$|\\$|EUR|€|GBP|£|AED|درهم|EGP|جنيه|KWD|QAR|BHD|OMR|JOD|TRY|INR|PKR|CNY)';
  var NUM = '(\\d{1,3}(?:,\\d{3})+(?:\\.\\d+)?|\\d+(?:\\.\\d+)?)';

  function curCode(c) {
    c = (c || '').toUpperCase();
    if (/^(SAR|SR|S\.R|ر\.س|رس|ريال|ريالا)$/i.test(c)) return 'SAR';
    if (c === 'US$' || c === '$') return 'USD';
    if (c === '€') return 'EUR';
    if (c === '£') return 'GBP';
    if (c === 'درهم') return 'AED';
    if (c === 'جنيه') return 'EGP';
    return c || 'SAR';
  }

  function toNum(s) { return parseFloat(String(s).replace(/,/g, '')); }

  // سطور بتتكلم عن الرصيد أو الحد المتاح — مبالغها مش هي مبلغ العملية
  var BALANCE_RE = /(رصيد|الرصيد|المتاح|متاح|balance|avail|available|limit|الحد|حد\s|المستحق|due|رسوم|fees?|vat|ضريبة|سعر\s*الصرف|بسعر|rate)/i;
  var TOTAL_RE = /(اجمالي|الاجمالي|المبلغ\s*بالريال|بالريال|total|sar\s*amount|القيمة\s*بالريال)/i;

  var OTP_RE = /(رمز\s*(التحقق|التفعيل|المرور|سري)|كلمة\s*المرور|OTP|one[\s-]*time|verification\s*code|passcode|لا\s*تشارك|do\s*not\s*share|كود\s*التحقق|رمز\s*الدخول)/i;
  var DECLINED_RE = /(مرفوض|مرفوضة|رفض|رفضت|تم\s*رفض|لم\s*تتم|غير\s*ناجح|فشل|declined|rejected|failed|unsuccessful|insufficient|غير\s*كاف)/i;
  var PROMO_RE = /(عرض\s*خاص|خصم\s*\d+\s*%|احصل|استمتع|اربح|سارع|promo|offer|win\b|cashback\s*offer)/i;

  // كلمات تحدد نوع العملية
  var RULES = [
    // دخل
    { re: /(راتب|salary|payroll|اجور)/i, type: 'income', kind: 'راتب' },
    { re: /(استرداد|استرجاع|مسترد|refund|reversal|reversed|عكس\s*عملية|الغاء\s*عملية)/i, type: 'income', kind: 'استرداد' },
    { re: /(حوالة\s*واردة|تحويل\s*وارد|حوالة\s*محلية\s*واردة|واردة|incoming\s*transfer|transfer\s*received|received\s*(a\s*)?transfer|credited|credit\s*transfer|تم\s*ايداع|ايداع|deposit|اضافة\s*مبلغ|تمت\s*اضافة|استلام\s*مبلغ|استلمت|you\s*received|cash\s*back|كاش\s*باك)/i, type: 'income', kind: 'إيداع' },
    // مصروف
    { re: /(سحب\s*نقدي|سحب|صراف|withdraw(al)?|atm|cash\s*withdrawal)/i, type: 'expense', kind: 'سحب نقدي' },
    { re: /(سداد|سدد|فاتورة|فواتير|bill\s*pay(ment)?|sadad|سداد\s*فاتورة|مدفوعات\s*حكومية|government\s*payment)/i, type: 'expense', kind: 'سداد' },
    { re: /(حوالة\s*صادرة|تحويل\s*صادر|حوالة\s*محلية\s*صادرة|حوالة\s*دولية|صادرة|outgoing\s*transfer|transfer\s*sent|you\s*sent|تحويل\s*الي|تحويل\s*الى|حوالة\s*الي|حوالة\s*الى|transfer\s*to|تم\s*تحويل)/i, type: 'expense', kind: 'تحويل' },
    { re: /(شراء|مشتريات|purchase|pos\b|نقاط\s*البيع|نقاط\s*بيع|apple\s*pay|ابل\s*باي|mada\s*pay|مدى\s*باي|اونلاين|انترنت|online|e-?commerce|spent|debited|خصم|مدين|debit|payment|دفع|مدفوعات|paid|اشتراك|subscription)/i, type: 'expense', kind: 'شراء' }
  ];

  function detectRule(text) {
    for (var i = 0; i < RULES.length; i++) if (RULES[i].re.test(text)) return RULES[i];
    return null;
  }

  function findAmount(lines) {
    var best = null, total = null, plain = null;
    var reA = new RegExp(CUR + '\\s*[:.]?\\s*' + NUM, 'i');
    var reB = new RegExp(NUM + '\\s*' + CUR, 'i');
    var reAmountLabel = new RegExp('(مبلغ|المبلغ|بمبلغ|قيمة|بقيمة|amount|amt|بـ|ب:|by|of)\\s*[:：]?\\s*' + NUM, 'i');
    for (var i = 0; i < lines.length; i++) {
      var line = lines[i];
      var m = line.match(reA), cur, val;
      if (m) { cur = m[1]; val = m[2]; }
      else { m = line.match(reB); if (m) { val = m[1]; cur = m[2]; } }
      if (!m) {
        var p = line.match(reAmountLabel);
        if (p && !BALANCE_RE.test(line) && plain === null) plain = { amount: toNum(p[2]), currency: 'SAR' };
        continue;
      }
      var cand = { amount: toNum(val), currency: curCode(cur) };
      if (!(cand.amount > 0)) continue;
      if (TOTAL_RE.test(line) && cand.currency === 'SAR') { total = cand; continue; }
      if (BALANCE_RE.test(line)) {
        // السطر فيه رصيد: خذ المبلغ اللي قبل كلمة الرصيد فقط
        var before = line.split(/رصيد|الرصيد|balance|المتاح|available|avail|limit|الحد|رسوم|fees?|بسعر|rate/i)[0];
        var mm = before.match(reA), mv, mc;
        if (mm) { mc = mm[1]; mv = mm[2]; } else { mm = before.match(reB); if (mm) { mv = mm[1]; mc = mm[2]; } }
        if (!mm) continue;
        cand = { amount: toNum(mv), currency: curCode(mc) };
      }
      if (!best) best = cand;
    }
    if (best && best.currency !== 'SAR' && total) {
      return { amount: total.amount, currency: 'SAR', original: best.amount, originalCurrency: best.currency };
    }
    if (best) return best;
    if (total) return total;
    return plain;
  }

  var STOP_MERCHANT = /^(sar|sr|ريال|مبلغ|بطاقة|card|في|on|at|من|الي|الى|رصيد|balance)$/i;

  function cleanMerchant(s) {
    if (!s) return '';
    s = s.replace(/\s+(on|في|بتاريخ|date|at\s*\d|\d{1,2}[\/-]\d{1,2}).*$/i, '')
      .replace(/\s*(SAR|SR|ريال)\s*[\d.,]+.*$/i, '')
      .replace(/[;:،,|*]+$/, '')
      .replace(/^[\s:：\-–*]+/, '')
      .trim();
    if (s.length > 40) s = s.slice(0, 40).trim();
    if (STOP_MERCHANT.test(s) || /^[\d\s.,:\/-]+$/.test(s)) return '';
    return s;
  }

  function findMerchant(lines, type) {
    var labels = type === 'income'
      ? /^(من|المرسل|من\s*حساب|sender|from)\s*[:：]?\s*(.+)$/i
      : /^(لدى|لدي|عند|التاجر|المتجر|اسم\s*التاجر|merchant|at|المستفيد|الي|الى|to|من|from|عبر\s*منفذ|محطة|جهة\s*السداد|المفوتر|biller)\s*[:：]?\s*(.+)$/i;
    for (var i = 0; i < lines.length; i++) {
      var l = lines[i].trim();
      var m = l.match(labels);
      if (m) {
        var lab = m[1];
        // "من:" في رسائل الراجحي بيكون رقم الحساب — نتجاهل لو كله أرقام
        var v = cleanMerchant(m[2]);
        if (v && !(/^(من|from)$/i.test(lab) && type === 'expense' && /^\d+$/.test(v))) return v;
      }
    }
    // صيغ الجمل الإنجليزية: "... at STARBUCKS on ..."
    var joined = lines.join(' ');
    var e = joined.match(/\b(?:at|from|to)\s+([A-Za-z0-9&'.\- ]{2,40}?)(?:\s+(?:on|using|with|via|card|ref|dated)\b|[.,;]|$)/i);
    if (e) { var v2 = cleanMerchant(e[1]); if (v2 && !/^(card|account|your)/i.test(v2)) return v2; }
    var a = joined.match(/(?:لدى|لدي|عند)\s+([^\n،,;]{2,40})/);
    if (a) return cleanMerchant(a[1]);
    return '';
  }

  function findCard(text) {
    var m = text.match(/(?:بطاقة|البطاقة|card|كارت|مدى|mada|visa|فيزا|ماستر|master(?:card)?|الحساب|حساب|account|acc|a\/c|ac)[^\d\n]{0,25}?[*x×•.]*\s*(\d{4})\b/i)
      || text.match(/[*x×•]{1,}\s*(\d{4})\b/i)
      || text.match(/(?:ending|ينتهي|المنتهية|منتهي)\s*(?:in|ب|بـ)?\s*[:]?\s*(\d{4})/i);
    return m ? m[1] : '';
  }

  function findChannel(text) {
    if (/apple\s*pay|ابل\s*باي|ابل-باي|ابل باي/i.test(text)) return 'Apple Pay';
    if (/google\s*pay|جوجل\s*باي/i.test(text)) return 'Google Pay';
    if (/mada\s*pay|مدى\s*باي/i.test(text)) return 'mada Pay';
    if (/(انترنت|اونلاين|online|e-?commerce|internet)/i.test(text)) return 'أونلاين';
    if (/(نقاط\s*البيع|نقاط\s*بيع|pos\b)/i.test(text)) return 'نقاط البيع';
    if (/(صراف|atm)/i.test(text)) return 'صراف';
    if (/(مدى|mada)/i.test(text)) return 'مدى';
    if (/(visa|فيزا|ائتمانية|credit\s*card)/i.test(text)) return 'بطاقة ائتمانية';
    return '';
  }

  var BANKS = [
    [/rajhi|الراجحي/i, 'الراجحي'], [/snb|ahli|الاهلي|الأهلي|ncb/i, 'الأهلي SNB'], [/riyad|الرياض/i, 'بنك الرياض'],
    [/alinma|الانماء|الإنماء/i, 'الإنماء'], [/sab\b|sabb|الاول|الأول/i, 'ساب'], [/bilad|البلاد/i, 'البلاد'],
    [/bsf|fransi|الفرنسي/i, 'السعودي الفرنسي'], [/anb|العربي/i, 'العربي الوطني'], [/jazira|الجزيرة|baj/i, 'الجزيرة'],
    [/saib|الاستثمار/i, 'الاستثمار'], [/stc\s*pay|stcpay|stc\s*bank|إس\s*تي\s*سي/i, 'STC Bank'], [/urpay|يور\s*باي/i, 'urpay'],
    [/d360|دال/i, 'D360'], [/meem|ميم/i, 'ميم'], [/tabby|تابي/i, 'تابي'], [/tamara|تمارا/i, 'تمارا'], [/barq|برق/i, 'برق'],
    [/enjaz|انجاز/i, 'إنجاز'], [/emirates\s*nbd|الامارات\s*دبي/i, 'الإمارات دبي الوطني'], [/gib|الخليج\s*الدولي/i, 'الخليج الدولي']
  ];
  function bankName(sender, body) {
    var s = (sender || '') + ' ';
    for (var i = 0; i < BANKS.length; i++) if (BANKS[i][0].test(s)) return BANKS[i][1];
    for (var j = 0; j < BANKS.length; j++) if (BANKS[j][0].test((body || '').slice(0, 60))) return BANKS[j][1];
    return sender || '';
  }

  /** الدالة الرئيسية */
  function parse(body, sender) {
    var raw = String(body || '');
    var text = normalize(raw);
    if (!text.trim()) return null;
    if (OTP_RE.test(text)) return null;
    if (DECLINED_RE.test(text)) return null;
    var rule = detectRule(text);
    var lines = text.split(/\n|;(?=\s*\D)|(?:\s{2,})/).map(function (l) { return l.trim(); }).filter(Boolean);
    var amt = findAmount(lines);
    if (!amt || !(amt.amount > 0)) return null;
    if (!rule) {
      // مبلغ بعملة بدون كلمة عملية واضحة — غالبًا إعلان أو تنبيه رصيد
      return null;
    }
    if (PROMO_RE.test(text) && !/(بطاقة|card|حساب|account)/i.test(text)) return null;
    var type = rule.type;
    var amountSAR = amt.currency === 'SAR' ? amt.amount : +(amt.amount * (FX[amt.currency] || 1)).toFixed(2);
    return {
      type: type,
      kind: rule.kind,
      amount: +amountSAR.toFixed(2),
      currency: 'SAR',
      originalAmount: amt.currency !== 'SAR' ? amt.amount : (amt.original || null),
      originalCurrency: amt.currency !== 'SAR' ? amt.currency : (amt.originalCurrency || null),
      fxEstimated: amt.currency !== 'SAR',
      merchant: findMerchant(lines, type) || rule.kind,
      card: findCard(text),
      channel: findChannel(text),
      bank: bankName(sender, text)
    };
  }

  // ===== التصنيف التلقائي =====
  var CATEGORY_KEYWORDS = {
    food: /(restaurant|مطعم|مطاعم|cafe|coffee|كافيه|قهوة|starbucks|ستاربكس|barn|بارنز|dunkin|kudu|كودو|albaik|البيك|mcdonald|ماكدونالدز|kfc|burger|برجر|pizza|بيتزا|shawarma|شاورما|herfy|هرفي|maestro|مايسترو|hungerstation|هنقرستيشن|jahez|جاهز|keeta|كيتا|marsool|مرسول|toyou|تويو|careem\s*food|chefz|ذا\s*شفز|tim\s*hortons|half\s*million|dr\.?\s*cafe|كرسبي|subway|domino|دومينوز|shake|bakery|مخبز|حلويات|sweets|juice|عصير|tea|شاي)/i,
    groceries: /(panda|بنده|بندة|carrefour|كارفور|danube|الدانوب|tamimi|التميمي|othaim|العثيمين|lulu|لولو|nesto|نستو|farm|المزرعة|سوبر\s*ماركت|supermarket|hyper|هايبر|بقالة|grocery|market|ماركت|nana|نعناع|bin\s*dawood|بن\s*داود|manuel|مانويل|ninja|نينجا|sprouts|اسواق)/i,
    transport: (/(petrol|aldrees|الدريس|sasco|ساسكو|naft|نفط|محطة|fuel|وقود|بنزين|gas\s*station|uber|اوبر|careem|كريم|bolt|jeeny|جيني|parking|مواقف|toll|darb|درب|saptco|سابتكو|riyadh\s*metro|مترو|car\s*wash|مغسلة|tyre|كفرات|taxi|تاكسي|yelo|يلو|budget\s*rent|theeb|ذيب|ksa\s*rail|سار)/i),
    bills: /(stc|اس\s*تي\s*سي|mobily|موبايلي|zain|زين|salam|سلام|virgin|فيرجن|lebara|ليبارا|electric|الكهرباء|كهرباء|sec\b|water|المياه|مياه|nwc|فاتورة|سداد|sadad|internet|انترنت|fiber|فايبر|absher|ابشر|muqeem|مقيم|ejar|ايجار|ejar|نفاذ|جوازات|مرور|traffic|بلدية|balady|بلدي|gosi|تامينات|zakat|زكاة)/i,
    shopping: /(amazon|امازون|noon|نون|jarir|جرير|extra|اكسترا|ikea|ايكيا|centrepoint|سنتربوينت|max\b|ماكس|h&m|zara|زارا|shein|شي\s*ان|namshi|نمشي|nike|adidas|mall|مول|ساكو|saco|home\s*centre|هوم\s*سنتر|abyat|ابيات|ali\s*express|temu|تيمو|store|متجر|redtag|ريدتاغ|lc\s*waikiki|apple\.com|apple\s*store|virgin\s*megastore|danat|العطور|عطور|perfume|abdul\s*samad|عبدالصمد|arabian\s*oud|العربية\s*للعود)/i,
    health: /(pharmac|صيدلية|صيدليات|nahdi|النهدي|aldawaa|الدواء|whites|وايتس|hospital|مستشفى|clinic|عيادة|مجمع\s*طبي|medical|طبي|dental|اسنان|lab|مختبر|optic|نظارات|تامين\s*طبي|bupa|بوبا|tawuniya|التعاونية|dr\s*sulaiman|الحبيب|habib|mouwasat|المواساة)/i,
    education: /(school|مدرسة|مدارس|university|جامعة|كلية|college|course|دورة|udemy|coursera|book|مكتبة|كتب|library|tuition|رسوم\s*دراسية|نور|madrasati|مدرستي|قرطاسية|stationery)/i,
    entertainment: /(netflix|نتفلكس|shahid|شاهد|osn|youtube|يوتيوب|spotify|سبوتيفاي|anghami|انغامي|apple\.com\/bill|itunes|google\s*play|playstation|بلايستيشن|xbox|steam|cinema|سينما|vox|muvi|amc|boulevard|بوليفارد|riyadh\s*season|موسم|webook|ويبوك|تذاكر|tickets|disney|ديزني|starzplay|ستارز|chatgpt|openai|claude|anthropic|canva|adobe|ادوبي|capcut)/i,
    travel: /(saudia|السعودية\s*للطيران|flynas|طيران\s*ناس|flyadeal|طيران\s*اديل|airline|طيران|hotel|فندق|فنادق|booking|بوكينج|agoda|اجودا|airbnb|almosafer|المسافر|flyin|فلاي\s*ان|tajawal|تجول|marriott|hilton|hyatt|visa\s*fee|تاشيرة|airport|مطار)/i,
    cash: /(atm|صراف|سحب\s*نقدي|cash\s*withdrawal)/i,
    transfer: /(تحويل|حوالة|transfer|stc\s*pay|urpay)/i
  };

  function autoCategory(tx) {
    var hay = normalize((tx.merchant || '') + ' ' + (tx.kind || '') + ' ' + (tx.note || ''));
    if (tx.type === 'income') {
      if (/راتب|salary|payroll/i.test(hay)) return 'salary';
      if (/استرداد|refund|reversal/i.test(hay)) return 'refund';
      return 'other_income';
    }
    if (tx.kind === 'سحب نقدي') return 'cash';
    var order = ['food', 'groceries', 'transport', 'health', 'entertainment', 'travel', 'shopping', 'education', 'bills', 'cash', 'transfer'];
    for (var i = 0; i < order.length; i++) if (CATEGORY_KEYWORDS[order[i]].test(hay)) return order[i];
    if (tx.kind === 'سداد') return 'bills';
    if (tx.kind === 'تحويل') return 'transfer';
    return 'other';
  }

  // مفتاح ثابت للتاجر عشان نكشف المتكرر ونحفظ قواعد التصنيف
  function merchantKey(m) {
    return normalize(m || '').toLowerCase()
      .replace(/[^a-zء-ي]+/g, ' ')
      .replace(/\b(llc|co|ltd|est|company|شركة|مؤسسة|ksa|sa|riyadh|الرياض|branch|فرع)\b/g, ' ')
      .replace(/\s+/g, ' ').trim().split(' ').slice(0, 3).join(' ');
  }

  function hash(str) {
    var h = 5381; str = String(str);
    for (var i = 0; i < str.length; i++) h = ((h << 5) + h + str.charCodeAt(i)) | 0;
    return (h >>> 0).toString(36);
  }

  var api = { parse: parse, normalize: normalize, autoCategory: autoCategory, merchantKey: merchantKey, hash: hash, bankName: bankName, FX: FX };
  if (typeof module !== 'undefined' && module.exports) module.exports = api;
  root.SmsParser = api;
})(typeof window !== 'undefined' ? window : this);
