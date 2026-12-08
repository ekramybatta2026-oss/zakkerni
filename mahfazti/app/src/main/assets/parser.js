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

  // ===== المتاجر المعروفة: اسم موحّد + فئة =====
  // كل فروع/صيغ نفس المتجر بتتجمع تحت اسم واحد (PANDA RETAIL CO 0123 = بنده)
  var BRANDS = [
    // سوبرماركت وبقالة
    [/panda|بنده|بندة/, 'بنده', 'groceries'], [/carrefour|كارفور/, 'كارفور', 'groceries'], [/danube|الدانوب/, 'الدانوب', 'groceries'],
    [/tamimi|التميمي/, 'أسواق التميمي', 'groceries'], [/othaim|العثيم/, 'أسواق العثيم', 'groceries'], [/lulu|لولو/, 'لولو', 'groceries'],
    [/nesto|نستو/, 'نستو', 'groceries'], [/\bfarm\b|المزرعة/, 'أسواق المزرعة', 'groceries'], [/bin\s*dawood|بن\s*داود/, 'بن داود', 'groceries'],
    [/manuel|مانويل/, 'مانويل', 'groceries'], [/\bnana\b|نعناع/, 'نعناع', 'groceries'], [/ninja|نينجا/, 'نينجا', 'groceries'],
    [/hyper\s*panda|هايبر\s*بنده/, 'بنده', 'groceries'], [/sprouts/, 'Sprouts', 'groceries'], [/al\s*raya|الراية/, 'الراية', 'groceries'],
    // مطاعم وقهوة
    [/albaik|al\s*baik|البيك/, 'البيك', 'food'], [/kudu|كودو/, 'كودو', 'food'], [/herfy|هرفي/, 'هرفي', 'food'],
    [/mcdonald|ماكدونالد/, 'ماكدونالدز', 'food'], [/\bkfc\b|كنتاكي/, 'KFC', 'food'], [/burger\s*king|برجر\s*كنج/, 'برجر كنج', 'food'],
    [/starbucks|ستاربكس/, 'ستاربكس', 'food'], [/barn'?s|بارنز/, 'بارنز', 'food'], [/dunkin|دانكن/, 'دانكن', 'food'],
    [/tim\s*hortons|تيم\s*هورتنز/, 'تيم هورتنز', 'food'], [/half\s*million|هاف\s*مليون/, 'هاف مليون', 'food'],
    [/dr\.?\s*cafe|د\.?\s*كيف/, 'د. كيف', 'food'], [/hunger\s*station|هنقرستيشن|هنقر/, 'هنقرستيشن', 'food'],
    [/jahez|جاهز/, 'جاهز', 'food'], [/keeta|كيتا/, 'كيتا', 'food'], [/marsool|مرسول/, 'مرسول', 'food'], [/toyou|تويو/, 'ToYou', 'food'],
    [/chefz|ذا\s*شفز/, 'ذا شفز', 'food'], [/domino|دومينوز/, 'دومينوز', 'food'], [/pizza\s*hut|بيتزا\s*هت/, 'بيتزا هت', 'food'],
    [/shawarmer|شاورمر/, 'شاورمر', 'food'], [/maestro|مايسترو/, 'مايسترو بيتزا', 'food'], [/al\s*romansiah|الرومانسية/, 'الرومانسية', 'food'],
    [/kfc|popeyes|بوبايز/, 'بوبايز', 'food'], [/subway|صب\s*واي/, 'صب واي', 'food'], [/krispy|كرسبي/, 'كرسبي كريم', 'food'],
    // السيارة
    [/aldrees|al\s*drees|الدريس/, 'الدريس', 'car'], [/sasco|ساسكو/, 'ساسكو', 'car'], [/petromin|بترومين/, 'بترومين', 'car'],
    [/naft|نفط/, 'نفط', 'car'], [/maraya|مرايا/, 'مرايا', 'car'], [/\bgas\s*station|محطة\s*وقود/, 'محطة وقود', 'car'],
    [/najm|نجم\s*لخدمات/, 'نجم', 'car'], [/saher|ساهر/, 'مخالفات ساهر', 'car'], [/muroor|المرور/, 'المرور', 'car'],
    [/abdul\s*latif\s*jameel|عبداللطيف\s*جميل|toyota|تويوتا/, 'تويوتا / ALJ', 'car'], [/mawgif|موقف|parking|مواقف/, 'مواقف', 'car'],
    [/car\s*wash|مغسلة\s*سيارات/, 'مغسلة سيارات', 'car'], [/tyre|tire|كفرات|اطارات/, 'إطارات', 'car'],
    // مواصلات
    [/uber|اوبر/, 'أوبر', 'transport'], [/careem|كريم/, 'كريم', 'transport'], [/bolt\b/, 'Bolt', 'transport'], [/jeeny|جيني/, 'جيني', 'transport'],
    [/riyadh\s*metro|مترو\s*الرياض|\bmetro\b/, 'مترو الرياض', 'transport'], [/saptco|سابتكو/, 'سابتكو', 'transport'], [/\bsar\b\s*rail|قطار/, 'القطار', 'transport'],
    // إيجار وسكن
    [/ejar|ايجار/, 'إيجار', 'rent'], [/\brent\b|real\s*estate|عقار/, 'إيجار', 'rent'],
    // كهرباء ومياه
    [/saudi\s*electric|\bsec\b|الكهرباء|كهرباء/, 'الكهرباء', 'utilities'], [/\bnwc\b|المياه|مياه/, 'المياه', 'utilities'], [/غاز|gas\s*co/, 'الغاز', 'utilities'],
    // اتصالات
    [/stc\s*pay|stc\s*bank|urpay/, 'محفظة رقمية', 'transfer'],
    [/\bstc\b|اس\s*تي\s*سي|الاتصالات\s*السعودية/, 'STC', 'telecom'], [/mobily|موبايلي/, 'موبايلي', 'telecom'], [/\bzain\b|زين/, 'زين', 'telecom'],
    [/salam\s*mobile|سلام/, 'سلام', 'telecom'], [/virgin\s*mobile|فيرجن\s*موبايل/, 'فيرجن موبايل', 'telecom'], [/lebara|ليبارا/, 'ليبارا', 'telecom'],
    // اشتراكات
    [/netflix|نتفلكس/, 'نتفلكس', 'subscriptions'], [/shahid|شاهد/, 'شاهد', 'subscriptions'], [/\bosn\b/, 'OSN+', 'subscriptions'],
    [/youtube|يوتيوب/, 'يوتيوب', 'subscriptions'], [/spotify|سبوتيفاي/, 'سبوتيفاي', 'subscriptions'], [/anghami|انغامي/, 'أنغامي', 'subscriptions'],
    [/apple\.com|itunes|icloud/, 'Apple', 'subscriptions'], [/google\s*\*|google\s*play|google\s*one/, 'Google', 'subscriptions'],
    [/chatgpt|openai/, 'ChatGPT', 'subscriptions'], [/anthropic|claude\.ai/, 'Claude', 'subscriptions'], [/canva/, 'Canva', 'subscriptions'],
    [/adobe|ادوبي/, 'Adobe', 'subscriptions'], [/capcut/, 'CapCut', 'subscriptions'], [/microsoft|msft/, 'Microsoft', 'subscriptions'],
    [/disney|ديزني/, 'ديزني+', 'subscriptions'], [/starz|ستارز/, 'STARZPLAY', 'subscriptions'], [/playstation|بلايستيشن|\bpsn\b/, 'PlayStation', 'subscriptions'],
    // تسوق أونلاين
    [/amazon|امازون/, 'أمازون', 'online'], [/\bnoon\b|نون/, 'نون', 'online'], [/aliexpress/, 'AliExpress', 'online'], [/temu|تيمو/, 'Temu', 'online'],
    [/shein|شي\s*ان/, 'شي إن', 'clothes'], [/namshi|نمشي/, 'نمشي', 'clothes'], [/trendyol|ترينديول/, 'Trendyol', 'clothes'],
    // ملابس
    [/zara|زارا/, 'زارا', 'clothes'], [/h\s*&\s*m|اتش\s*اند\s*ام/, 'H&M', 'clothes'], [/centrepoint|centerpoint|سنتربوينت/, 'سنتربوينت', 'clothes'],
    [/\bmax\b|ماكس/, 'ماكس', 'clothes'], [/redtag|red\s*tag|ريدتاغ/, 'ريدتاغ', 'clothes'], [/waikiki|وايكيكي/, 'LC Waikiki', 'clothes'],
    [/nike|نايكي/, 'نايكي', 'clothes'], [/adidas|اديداس/, 'أديداس', 'clothes'], [/splash|سبلاش/, 'سبلاش', 'clothes'], [/shoe|احذية/, 'أحذية', 'clothes'],
    // إلكترونيات
    [/jarir|جرير/, 'جرير', 'electronics'], [/extra|اكسترا/, 'إكسترا', 'electronics'], [/apple\s*store|apple\s*riyadh/, 'Apple Store', 'electronics'],
    [/samsung|سامسونج/, 'سامسونج', 'electronics'], [/virgin\s*megastore/, 'فيرجن ميجاستور', 'electronics'], [/vivo|فيفو/, 'vivo', 'electronics'],
    // البيت
    [/ikea|ايكيا/, 'ايكيا', 'home'], [/home\s*centre|home\s*center|هوم\s*سنتر/, 'هوم سنتر', 'home'], [/saco|ساكو/, 'ساكو', 'home'],
    [/abyat|ابيات/, 'أبيات', 'home'], [/pan\s*home|بان\s*هوم/, 'بان هوم', 'home'], [/home\s*box|هوم\s*بوكس/, 'هوم بوكس', 'home'], [/\bace\b/, 'ACE', 'home'],
    // صحة
    [/nahdi|النهدي/, 'صيدلية النهدي', 'health'], [/aldawaa|al\s*dawaa|الدواء/, 'صيدلية الدواء', 'health'], [/whites|وايتس/, 'صيدلية وايتس', 'health'],
    [/habib|الحبيب/, 'د. سليمان الحبيب', 'health'], [/mouwasat|المواساة/, 'المواساة', 'health'], [/bupa|بوبا/, 'بوبا', 'health'], [/tawuniya|التعاونية/, 'التعاونية', 'health'],
    // عناية شخصية
    [/salon|صالون|barber|حلاق|spa\b|سبا/, 'صالون / حلاق', 'personal'], [/perfume|عطور|arabian\s*oud|العربية\s*للعود|abdul\s*samad|عبدالصمد/, 'عطور', 'personal'],
    // رسوم حكومية
    [/absher|ابشر/, 'أبشر', 'government'], [/muqeem|مقيم/, 'مقيم', 'government'], [/jawazat|الجوازات/, 'الجوازات', 'government'],
    [/balady|بلدي/, 'بلدي', 'government'], [/gosi|التامينات/, 'التأمينات', 'government'], [/مدفوعات\s*حكومية|government\s*payment|sadad\s*gov/, 'مدفوعات حكومية', 'government'],
    // أقساط
    [/tabby|تابي/, 'تابي', 'installments'], [/tamara|تمارا/, 'تمارا', 'installments'], [/emkan|امكان/, 'إمكان', 'installments'],
    // صدقات
    [/ehsan|احسان/, 'منصة إحسان', 'charity'], [/جود\s*الاسكان|jood/, 'جود الإسكان', 'charity'], [/charity|donation|تبرع|جمعية|صدقة|زكاة|zakat/, 'تبرعات وصدقات', 'charity'],
    // سفر
    [/saudia|السعودية\s*للطيران/, 'الخطوط السعودية', 'travel'], [/flynas|طيران\s*ناس/, 'طيران ناس', 'travel'], [/flyadeal|طيران\s*اديل/, 'طيران أديل', 'travel'],
    [/booking\.com|بوكينج/, 'Booking', 'travel'], [/agoda|اجودا/, 'أجودا', 'travel'], [/airbnb/, 'Airbnb', 'travel'], [/almosafer|المسافر/, 'المسافر', 'travel'],
    // ترفيه
    [/\bvox\b/, 'VOX Cinemas', 'entertainment'], [/muvi|موفي/, 'موفي سينما', 'entertainment'], [/\bamc\b/, 'AMC', 'entertainment'],
    [/webook|ويبوك/, 'ويبوك', 'entertainment'], [/boulevard|بوليفارد/, 'بوليفارد', 'entertainment'],
    // تعليم
    [/udemy/, 'Udemy', 'education'], [/coursera/, 'Coursera', 'education'], [/مدارس|school/, 'مدارس', 'education']
  ];

  // كلمات عامة لو المتجر مش معروف
  var CATEGORY_KEYWORDS = [
    ['groceries', /(supermarket|super\s*market|hyper|سوبر\s*ماركت|هايبر|بقالة|تموينات|grocery|market|ماركت|اسواق|خضار|مخبز|bakery|لحوم|ملحمة|butcher|دواجن)/],
    ['food', /(restaurant|مطعم|مطاعم|cafe|caf[eé]|coffee|كافيه|كوفي|قهوة|burger|برجر|pizza|بيتزا|shawarma|شاورما|grill|مشويات|كباب|sweets|حلويات|juice|عصير|بوفيه|food|فول|مندي|بخاري)/],
    ['car', /(petrol|fuel|وقود|بنزين|محطة|station|auto|سيارات|ورشة|workshop|قطع\s*غيار|spare\s*parts|زيوت|oil\s*change|car\s*care|تشليح|سمكرة|ميكانيكا|تظليل)/],
    ['transport', /(taxi|تاكسي|ride|توصيل\s*ركاب|bus|باص)/],
    ['rent', /(rent|ايجار|إيجار|عقار|سكن|شقة)/],
    ['utilities', /(electric|كهرباء|water|مياه|gas|غاز)/],
    ['telecom', /(telecom|اتصالات|mobile|جوال|internet|انترنت|fiber|فايبر|data|باقة|recharge|شحن\s*رصيد)/],
    ['health', /(pharmac|صيدلي|hospital|مستشفى|clinic|عيادة|مجمع\s*طبي|medical|طبي|dental|اسنان|lab\b|مختبر|optic|نظارات|تحاليل)/],
    ['education', /(university|جامعة|كلية|college|academy|اكاديمية|course|دورة|book|مكتبة|كتب|library|قرطاسية|stationery|tuition|رسوم\s*دراسية)/],
    ['clothes', /(fashion|ازياء|clothing|ملابس|boutique|بوتيك|عبايات|abaya|tailor|خياط)/],
    ['electronics', /(electronic|الكترونيات|mobile\s*shop|جوالات|computer|كمبيوتر)/],
    ['home', /(furniture|اثاث|مفروشات|home|منزل|ادوات\s*منزلية|سباكة|كهربائيات|hardware|عدد)/],
    ['personal', /(salon|صالون|حلاق|barber|cosmetic|تجميل|makeup|ميكب|عطر|perfume)/],
    ['entertainment', /(cinema|سينما|ticket|تذاكر|park|ملاهي|games|العاب|bowling|ترفيه)/],
    ['travel', /(hotel|فندق|فنادق|airline|طيران|airport|مطار|travel|سفر|سياحة|تاشيرة|visa\s*fee)/],
    ['government', /(حكومي|government|رسوم|fees|غرامة|مخالفة)/],
    ['charity', /(صدقة|تبرع|زكاة|charity|donat)/]
  ];

  var AR_LETTER = /[\u0621-\u064a]/;
  function lowerNorm(s) { return normalize(s || '').toLowerCase(); }

  function brandOf(merchant) {
    var m = lowerNorm(merchant);
    if (!m) return null;
    for (var i = 0; i < BRANDS.length; i++) {
      var re = new RegExp(BRANDS[i][0].source, 'g'), x;
      while ((x = re.exec(m))) {
        if (!x[0]) { re.lastIndex++; continue; }
        // الكلمات العربية لازم تكون كلمة كاملة (عشان "عبدالكريم" ما تبقاش "كريم")
        if (/[\u0621-\u064a]/.test(x[0])) {
          var bf = m.charAt(x.index - 1), af = m.charAt(x.index + x[0].length);
          if (AR_LETTER.test(bf) || AR_LETTER.test(af)) continue;
        }
        return { name: BRANDS[i][1], cat: BRANDS[i][2] };
      }
    }
    return null;
  }

  // اسم موحّد للمتجر: المعروف بالاسم العربي، والباقي بعد تنظيف أرقام الفروع والمدينة
  function storeName(merchant) {
    var b = brandOf(merchant);
    if (b) return b.name;
    var s = normalize(merchant || '')
      .replace(/https?:\/\/|www\./gi, '')
      .replace(/\.(com|sa|net)\b.*$/i, '')
      .replace(/[#*]+\s*\d*/g, ' ')
      .replace(/\b\d{2,}\b/g, ' ')
      .replace(/\b(llc|co|ltd|est|inc|company|trading|branch|br|ksa|sa|sau|riyadh|riyad|jeddah|dammam|khobar|makkah|madinah|olaya|branch\s*\d*)\b\.?/gi, ' ')
      .replace(/(شركة|مؤسسة|فرع|الرياض|جدة|الدمام)/g, ' ')
      .replace(/[_\-–|]+/g, ' ')
      .replace(/\s+/g, ' ').trim();
    return s || String(merchant || '').trim();
  }

  function autoCategory(tx) {
    var hay = lowerNorm((tx.merchant || '') + ' ' + (tx.note || ''));
    if (tx.type === 'income') {
      if (/راتب|salary|payroll/.test(hay + ' ' + lowerNorm(tx.kind))) return 'salary';
      if (/استرداد|refund|reversal/.test(hay + ' ' + lowerNorm(tx.kind))) return 'refund';
      return 'other_income';
    }
    if (tx.kind === 'سحب نقدي') return 'cash';
    var b = brandOf(tx.merchant);
    if (b) return b.cat;
    for (var i = 0; i < CATEGORY_KEYWORDS.length; i++) if (CATEGORY_KEYWORDS[i][1].test(hay)) return CATEGORY_KEYWORDS[i][0];
    if (tx.kind === 'سداد') return 'utilities';
    if (tx.kind === 'تحويل') return 'transfer';
    return 'other';
  }

  // مفتاح ثابت للمتجر (لتجميع كل الفروع والصيغ وكشف المتكرر وحفظ قواعد الفئات)
  function merchantKey(m) {
    return lowerNorm(storeName(m))
      .replace(/[^a-z0-9&ء-ي]+/g, ' ')
      .replace(/\s+/g, ' ').trim();
  }

  function hash(str) {
    var h = 5381; str = String(str);
    for (var i = 0; i < str.length; i++) h = ((h << 5) + h + str.charCodeAt(i)) | 0;
    return (h >>> 0).toString(36);
  }

  var api = { parse: parse, normalize: normalize, autoCategory: autoCategory, merchantKey: merchantKey, storeName: storeName, brandOf: brandOf, hash: hash, bankName: bankName, FX: FX };
  if (typeof module !== 'undefined' && module.exports) module.exports = api;
  root.SmsParser = api;
})(typeof window !== 'undefined' ? window : this);
