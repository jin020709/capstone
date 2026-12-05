/* CPU · 그래픽카드 분류 — 다나와 상세검색 항목을 그대로 따름
   CPU : 제조사 · 코드 네임 · CPU 종류 · 소켓 구분 · 코어 수 · 스레드 수
   그래픽카드 : 제조사 · 칩셋 제조사 · 제품 시리즈 · 칩셋 · 메모리 용량
   상품명만 보고 판정함. 서버가 facetGroups 를 보내 주기 전까지 화면에서 쓰는 임시 분류.
   GP.parts.classify(name) → { kind: 'cpu' | 'gpu', tags: {...}, sort: {...} } 또는 null */
(function () {
  var GP = window.GP = window.GP || {};

  // 액세서리 · 완제품 · 중고는 분류하지 않음 (쿨러 · 노트북 · 본체 등)
  var NOT_PART = /t-?shirt|티셔츠|magnet|keychain|key\s*chain|porte-cl|sticker|poster|\bmug\b|ornament|jewel|earring|necklace|cufflink|gift|mainboard|motherboard|메인보드|cooler|쿨러|\bfan\b|thermal|paste|bracket|holder|backplate|riser|cable|\bused\b|중고|refurb/i;
  // 노트북 · 본체 완제품은 빼되, '노트북용 CPU(프로세서)' 단품은 분류함
  var SYSTEM = /laptop|notebook|노트북|desktop\s*pc|gaming\s*pc|gaming\s*computer|prebuilt|완제품|본체|mini\s*pc/i;
  var CHIP_ONLY = /processor|\bcpu\b|프로세서/i;

  // 코어 · 스레드 (다나와 표기: P8+E12코어 → 20코어). 표에 없는 모델은 해당 줄에서 빠짐
  var CORES = {
    // 인텔 코어 울트라 시리즈2
    '285K': [24, 24], '285': [24, 24], '270K': [24, 24], '265K': [20, 20], '265KF': [20, 20], '265F': [20, 20], '265': [20, 20],
    '250K': [18, 18], '245K': [14, 14], '245KF': [14, 14], '245': [14, 14], '235': [14, 14], '225F': [10, 10], '225': [10, 10],
    // 인텔 12~14세대
    '14900K': [24, 32], '14900KF': [24, 32], '14700K': [20, 28], '14700KF': [20, 28], '14700F': [20, 28], '14600K': [14, 20], '14600KF': [14, 20],
    '14400F': [10, 16], '14400': [10, 16], '14100F': [4, 8], '13900K': [24, 32], '13700K': [16, 24], '13600K': [14, 20], '13400F': [10, 16], '13400': [10, 16],
    '12900K': [16, 24], '12700K': [12, 20], '12600K': [10, 16], '12400F': [6, 12], '12400': [6, 12], '12100F': [4, 8], '12100': [4, 8],
    // AMD
    '9950X3D': [16, 32], '9950X': [16, 32], '9900X3D': [12, 24], '9900X': [12, 24], '9800X3D': [8, 16], '9700X': [8, 16], '9600X': [6, 12], '9600': [6, 12],
    '7950X3D': [16, 32], '7950X': [16, 32], '7900X': [12, 24], '7800X3D': [8, 16], '7700X': [8, 16], '7700': [8, 16], '7600X': [6, 12], '7600': [6, 12], '7500F': [6, 12],
    '8700G': [8, 16], '8600G': [6, 12], '8500G': [6, 12],
    // EPYC 4005 (AM5, 젠5) · 4004 (AM5, 젠4)
    '4585PX': [16, 32], '4565P': [16, 32], '4545P': [16, 32], '4465P': [12, 24], '4345P': [8, 16], '4245P': [6, 12],
    '4584PX': [16, 32], '4564P': [16, 32], '4484PX': [12, 24], '4464P': [12, 24], '4364P': [8, 16], '4344P': [8, 16], '4244P': [6, 12], '4124P': [4, 8],
    '5950X': [16, 32], '5900X': [12, 24], '5800X3D': [8, 16], '5800X': [8, 16], '5700X3D': [8, 16], '5700X': [8, 16], '5700G': [8, 16], '5600X': [6, 12], '5600': [6, 12], '5600G': [6, 12], '5500': [6, 12]
  };

  function cpu(n) {
    var m, maker, code, kind, socket, model, codeYear;
    if ((m = n.match(/(?:core\s*)?ultra\s*([579])\s*(?:processor\s*)?-?\s*(2\d{2}[a-z]{0,2})(\s*plus)?/i)) || (m = n.match(/울트라\s*([579])\s*(?:시리즈\s*2\s*)?(2\d{2}[a-z]{0,2})(\s*plus)?/i))) {
      maker = '인텔'; model = m[2].toUpperCase();
      var refresh = !!m[3] || /리프레시|refresh/i.test(n);
      code = refresh ? '애로우레이크-R' : '애로우레이크'; codeYear = refresh ? 2026 : 2024;
      kind = '코어 울트라' + m[1] + ' 시리즈2'; socket = '인텔(소켓1851)';
    } else if ((m = n.match(/\bi([3579])\s*-?\s*(1[0-4])(\d{3}[a-z]{0,2})/i))) {
      maker = '인텔'; model = (m[2] + m[3]).toUpperCase();
      var g = Number(m[2]);
      code = { 14: '랩터레이크-R', 13: '랩터레이크', 12: '엘더레이크', 11: '로켓레이크', 10: '코멧레이크' }[g];
      codeYear = { 14: 2023, 13: 2022, 12: 2021, 11: 2021, 10: 2020 }[g];
      kind = '코어 i' + m[1] + ' ' + g + '세대'; socket = g >= 12 ? '인텔(소켓1700)' : '인텔(소켓1200)';
    } else if ((m = n.match(/ryzen\s*([3579])\s*(?:pro\s*)?(\d{4}[a-z0-9]{0,3})/i)) || (m = n.match(/라이젠\s*([3579])(?:\s*-\s*\d세대)?\s*(\d{4}[a-z0-9]{0,3})/i))) {
      maker = 'AMD'; model = m[2].toUpperCase();
      var s = model[0], apu = /G$/.test(model.replace(/X3D$/, ''));
      // 다나와 표기: 라이젠7-6세대 9800X3D (그래니트 릿지)
      var info = {
        '9': ['그래니트 릿지', 2024, '6세대', 'AMD(소켓AM5)'],
        '8': ['피닉스', 2024, '5세대', 'AMD(소켓AM5)'],
        '7': ['라파엘', 2022, '5세대', 'AMD(소켓AM5)'],
        '5': [apu ? '세잔' : '버미어', 2020, '4세대', 'AMD(소켓AM4)']
      }[s];
      if (!info) return null;
      code = info[0]; codeYear = info[1]; kind = '라이젠' + m[1] + '-' + info[2]; socket = info[3];
    } else if ((m = n.match(/epyc\s*(?:™\s*)?(4\d{2}[45]p?x?)/i)) || (m = n.match(/epyc\s*(?:™\s*)?(4\d{3}p?x?)/i))) {
      // EPYC 4004 · 4005 : 라이젠과 같은 AM5 소켓 서버용 (9950X 대신 추천되는 4585PX 등)
      maker = 'AMD'; model = m[1].toUpperCase();
      var five = model[3] === '5';
      code = five ? '그라도' : '라파엘'; codeYear = five ? 2025 : 2024;
      kind = 'EPYC ' + (five ? '4005' : '4004'); socket = 'AMD(소켓AM5)';
    } else if ((m = n.match(/\bi([3579])\s*-?\s*([2-9])(\d{2,3})([a-z]{0,2})\b/i)) || (m = n.match(/\bi([3579])\s*-?\s*(\d)(\d{2})([a-z]{0,2})\b/i))) {
      // 구형 인텔 코어 (1~9세대). 세 자리(620M)는 1세대
      maker = '인텔'; model = (m[2] + m[3] + m[4]).toUpperCase();
      var og = m[3].length === 2 ? 1 : Number(m[2]);
      var mobile = /^(m|qm|hq|h|u|y|mq|xm|hk)$/i.test(m[4]) || /laptop|notebook|mobile|pga988|socket\s*g[12]/i.test(n);
      code = ['', '네할렘', '샌디브릿지', '아이비브릿지', '하스웰', '브로드웰', '스카이레이크', '카비레이크', '커피레이크', '커피레이크-R'][og];
      codeYear = [0, 2010, 2011, 2012, 2013, 2015, 2015, 2017, 2017, 2018][og];
      kind = '코어 i' + m[1] + ' ' + og + '세대';
      socket = mobile ? '인텔(노트북용)' : ({ 1: '인텔(소켓1156)', 2: '인텔(소켓1155)', 3: '인텔(소켓1155)', 4: '인텔(소켓1150)', 5: '인텔(소켓1150)' }[og] || (og >= 8 ? '인텔(소켓1151v2)' : '인텔(소켓1151)'));
    } else if ((m = n.match(/xeon\s*(?:(platinum|gold|silver|bronze|e[357])[-\s]*)?/i))) {
      maker = '인텔'; model = '';
      code = '제온'; codeYear = 2000;
      kind = '제온' + (m[1] ? ' ' + m[1][0].toUpperCase() + m[1].slice(1).toLowerCase() : '');
      socket = null;
    } else if ((m = n.match(/\b(fx|a\d{1,2})[-\s]?(\d{4})/i)) && /amd|fx-|socket|processor|cpu/i.test(n)) {
      maker = 'AMD'; model = '';
      var fx = /^fx$/i.test(m[1]);
      code = fx ? '불도저 · 파일드라이버' : 'APU (A 시리즈)'; codeYear = 2012;
      kind = fx ? 'FX 시리즈' : 'A 시리즈'; socket = null;
    } else return null;
    // 소켓 · 코어 수가 표에 없으면 상품명에서 읽음 (LGA1150, Socket AM4, 12 Core, Quad-Core 등)
    if (!socket) {
      var sk = n.match(/(?:fc)?lga\s*-?\s*(\d{3,4}(?:-\d)?)/i) || n.match(/socket\s*(am\d\+?|fm\d\+?|\d{3,4})/i);
      socket = sk ? (/^\d/.test(sk[1]) ? '인텔(소켓' + sk[1] + ')' : 'AMD(소켓' + sk[1].toUpperCase() + ')') : null;
    }
    var tags = { maker: maker, code: code === '제온' ? '제온 (서버용)' : code + ' (' + codeYear + ')', kind: kind };
    if (socket) tags.socket = socket;
    var c = CORES[model];
    if (!c) {
      var WORD = { dual: 2, quad: 4, six: 6, hexa: 6, eight: 8, octa: 8, ten: 10, twelve: 12 };
      var cm = n.match(/(\d{1,2})\s*-?\s*cores?\b/i) || n.match(/\b(dual|quad|six|hexa|eight|octa|ten|twelve)\s*-?\s*core/i);
      if (cm) c = [WORD[String(cm[1]).toLowerCase()] || Number(cm[1]), 0];
    }
    if (c) { tags.cores = c[0] + '코어'; if (c[1]) tags.threads = c[1] + '스레드'; }
    return { kind: 'cpu', tags: tags, sort: { code: codeYear, kind: (maker === '인텔' ? 1e6 : 0) + Number((kind.match(/\d/) || [0])[0]) * 10000 + codeYear, cores: c ? c[0] : 0, threads: c ? c[1] : 0 } };
  }

  // 그래픽카드 제조사 (보드 제조사) — 다나와 표기
  var BOARD = [
    ['ASUS', /\basus\b|\brog\b|\btuf\b/i], ['MSI', /\bmsi\b/i], ['GIGABYTE', /gigabyte|\baorus\b/i], ['ZOTAC', /zotac/i],
    ['PALIT', /palit/i], ['GAINWARD', /gainward/i], ['INNO3D', /inno3d/i], ['이엠텍', /emtek|이엠텍/i], ['갤럭시', /galax|갤럭시/i],
    ['MANLI', /manli/i], ['COLORFUL', /colorful/i], ['PNY', /\bpny\b/i], ['SAPPHIRE', /sapphire/i], ['PowerColor', /powercolor/i],
    ['XFX', /\bxfx\b/i], ['ASRock', /asrock/i], ['ACER', /\bacer\b|predator/i], ['SPARKLE', /sparkle/i]
  ];
  function board(n) {
    for (var i = 0; i < BOARD.length; i++) if (BOARD[i][1].test(n)) return BOARD[i][0];
    return null;
  }

  function gpu(n) {
    var m, chipMaker, series, chip, sortSeries, num;
    if ((m = n.match(/\b(rtx|gtx)\s*-?\s*(\d{4})\s*(ti\s*super|ti|super)?/i))) {
      chipMaker = 'NVIDIA'; num = m[2];
      var fam = num.slice(0, 2);
      series = m[1].toUpperCase() === 'GTX' ? '지포스 ' + fam : '지포스 RTX ' + fam;
      var suf = m[3] ? ' ' + m[3].toLowerCase().replace(/\s+/g, ' ').replace('ti', 'Ti').replace('super', 'SUPER') : '';
      chip = m[1].toUpperCase() + ' ' + num + suf;
      sortSeries = Number(fam);
    } else if ((m = n.match(/\brx\s*-?\s*(\d{4})\s*(xtx|xt|gre)?/i))) {
      chipMaker = 'AMD(ATi)'; num = m[1];
      series = '라데온 RX ' + num[0] + '000';
      chip = 'RX ' + num + (m[2] ? ' ' + m[2].toUpperCase() : '');
      sortSeries = Number(num[0]) * 10 - 5;
    } else if ((m = n.match(/\barc\s*(?:pro\s*)?([ab])(\d{3})/i))) {
      chipMaker = 'Intel'; num = m[2];
      series = 'Arc ' + m[1].toUpperCase();
      chip = 'Arc ' + m[1].toUpperCase() + num;
      sortSeries = m[1].toUpperCase() === 'B' ? 2 : 1;
    } else return null;
    var tags = { chipMaker: chipMaker, series: series, chip: chip };
    var b = board(n); if (b) tags.maker = b;
    var mem = n.match(/(\d{1,2})\s*GB/i);
    if (mem && Number(mem[1]) >= 2 && Number(mem[1]) <= 48) tags.memory = Number(mem[1]) + 'GB';
    return { kind: 'gpu', tags: tags, sort: { series: sortSeries, chip: Number(num) + (/ti|xt/i.test(chip) ? 0.5 : 0) + (/super|xtx/i.test(chip) ? 0.3 : 0), memory: mem ? Number(mem[1]) : 0 } };
  }

  function classify(name) {
    var n = String(name || '');
    if (NOT_PART.test(n)) return null;
    if (SYSTEM.test(n) && !CHIP_ONLY.test(n)) return null;
    return gpu(n) || cpu(n);
  }

  // 필터 줄: [태그 키, 이름, 정렬 키] — 다나와 상세검색 순서
  var ROWS = {
    cpu: [['maker', '제조사'], ['code', '코드 네임', 'code'], ['kind', 'CPU 종류', 'kind'], ['socket', '소켓 구분'], ['cores', '코어 수', 'cores'], ['threads', '스레드 수', 'threads']],
    gpu: [['maker', '제조사'], ['chipMaker', '칩셋 제조사'], ['series', '제품 시리즈', 'series'], ['chip', '칩셋', 'chip'], ['memory', '메모리 용량', 'memory']]
  };

  // 같은 시리즈 다른 모델 (다나와처럼 옆 모델로 바로 넘어가기). 검색 결과가 한 모델뿐이어도 보여줌
  var FAMILIES = [
    { id: 'ryzen9000', label: '라이젠 9000 시리즈', test: function (t) { return /그래니트 릿지/.test(t.code || ''); },
      models: [['라이젠 5 9600X', '9600X'], ['라이젠 7 9700X', '9700X'], ['라이젠 7 9800X3D', '9800X3D'], ['라이젠 9 9900X', '9900X'], ['라이젠 9 9950X', '9950X'], ['라이젠 9 9950X3D', '9950X3D']] },
    { id: 'ryzen7000', label: '라이젠 7000 시리즈', test: function (t) { return /라파엘/.test(t.code || '') && /라이젠/.test(t.kind || ''); },
      models: [['라이젠 5 7500F', '7500F'], ['라이젠 5 7600X', '7600X'], ['라이젠 7 7700X', '7700X'], ['라이젠 7 7800X3D', '7800X3D'], ['라이젠 9 7900X', '7900X'], ['라이젠 9 7950X3D', '7950X3D']] },
    { id: 'ryzen5000', label: '라이젠 5000 시리즈', test: function (t) { return /버미어|세잔/.test(t.code || ''); },
      models: [['라이젠 5 5600', '5600'], ['라이젠 5 5600X', '5600X'], ['라이젠 7 5700X3D', '5700X3D'], ['라이젠 7 5800X3D', '5800X3D'], ['라이젠 9 5900X', '5900X'], ['라이젠 9 5950X', '5950X']] },
    { id: 'epyc4005', label: 'EPYC 4005 (AM5 서버용)', test: function (t) { return /EPYC/.test(t.kind || ''); },
      models: [['EPYC 4245P', '4245P'], ['EPYC 4345P', '4345P'], ['EPYC 4465P', '4465P'], ['EPYC 4565P', '4565P'], ['EPYC 4585PX', '4585PX']] },
    { id: 'ultra2', label: '코어 울트라 시리즈2', test: function (t) { return /애로우레이크/.test(t.code || ''); },
      models: [['코어 울트라 5 225F', '225F'], ['코어 울트라 5 245K', '245K'], ['코어 울트라 7 265K', '265K'], ['코어 울트라 9 285K', '285K']] },
    { id: 'intel14', label: '코어 12~14세대', test: function (t) { return /랩터레이크|엘더레이크/.test(t.code || ''); },
      models: [['i5-12400F', '12400F'], ['i5-14400F', '14400F'], ['i5-14600K', '14600K'], ['i7-14700K', '14700K'], ['i9-14900K', '14900K']] },
    { id: 'rtx50', label: '지포스 RTX 50', test: function (t) { return t.series === '지포스 RTX 50'; },
      models: [['RTX 5060', 'RTX 5060'], ['RTX 5060 Ti', 'RTX 5060 Ti'], ['RTX 5070', 'RTX 5070'], ['RTX 5070 Ti', 'RTX 5070 Ti'], ['RTX 5080', 'RTX 5080'], ['RTX 5090', 'RTX 5090']] },
    { id: 'rtx40', label: '지포스 RTX 40', test: function (t) { return t.series === '지포스 RTX 40'; },
      models: [['RTX 4060', 'RTX 4060'], ['RTX 4060 Ti', 'RTX 4060 Ti'], ['RTX 4070', 'RTX 4070'], ['RTX 4070 SUPER', 'RTX 4070 SUPER'], ['RTX 4080 SUPER', 'RTX 4080 SUPER'], ['RTX 4090', 'RTX 4090']] },
    { id: 'rx9000', label: '라데온 RX 9000', test: function (t) { return /RX 9000/.test(t.series || ''); },
      models: [['RX 9060 XT', 'RX 9060 XT'], ['RX 9070', 'RX 9070'], ['RX 9070 XT', 'RX 9070 XT']] },
    { id: 'rx7000', label: '라데온 RX 7000', test: function (t) { return /RX 7000/.test(t.series || ''); },
      models: [['RX 7600', 'RX 7600'], ['RX 7700 XT', 'RX 7700 XT'], ['RX 7800 XT', 'RX 7800 XT'], ['RX 7900 GRE', 'RX 7900 GRE'], ['RX 7900 XTX', 'RX 7900 XTX']] }
  ];
  // 결과에서 가장 많이 나온 시리즈 하나를 골라 그 시리즈 모델 목록을 돌려줌
  function related(items) {
    var cnt = {};
    (items || []).forEach(function (it) {
      var p = it._part !== undefined ? it._part : classify(it.name);
      if (!p) return;
      for (var i = 0; i < FAMILIES.length; i++) if (FAMILIES[i].test(p.tags)) { cnt[i] = (cnt[i] || 0) + 1; break; }
    });
    var best = -1, n = 0;
    Object.keys(cnt).forEach(function (k) { if (cnt[k] > n) { n = cnt[k]; best = Number(k); } });
    return best < 0 ? null : FAMILIES[best];
  }

  GP.parts = { classify: classify, ROWS: ROWS, related: related };
})();
