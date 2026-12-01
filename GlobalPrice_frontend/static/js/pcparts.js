/* CPU · 그래픽카드 분류 — 다나와 상세검색 항목을 그대로 따름
   CPU : 제조사 · 코드 네임 · CPU 종류 · 소켓 구분 · 코어 수 · 스레드 수
   그래픽카드 : 제조사 · 칩셋 제조사 · 제품 시리즈 · 칩셋 · 메모리 용량
   상품명만 보고 판정함. 서버가 facetGroups 를 보내 주기 전까지 화면에서 쓰는 임시 분류.
   GP.parts.classify(name) → { kind: 'cpu' | 'gpu', tags: {...}, sort: {...} } 또는 null */
(function () {
  var GP = window.GP = window.GP || {};

  // 액세서리 · 완제품 · 중고는 분류하지 않음 (쿨러 · 노트북 · 본체 등)
  var NOT_PART = /cooler|쿨러|\bfan\b|thermal|paste|bracket|holder|backplate|riser|cable|laptop|notebook|노트북|desktop\s*pc|gaming\s*pc|완제품|본체|mini\s*pc|\bused\b|중고|refurb/i;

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
    } else return null;
    var tags = { maker: maker, code: code + ' (' + codeYear + ')', kind: kind, socket: socket };
    var c = CORES[model];
    if (c) { tags.cores = c[0] + '코어'; tags.threads = c[1] + '스레드'; }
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
    return gpu(n) || cpu(n);
  }

  // 필터 줄: [태그 키, 이름, 정렬 키] — 다나와 상세검색 순서
  var ROWS = {
    cpu: [['maker', '제조사'], ['code', '코드 네임', 'code'], ['kind', 'CPU 종류', 'kind'], ['socket', '소켓 구분'], ['cores', '코어 수', 'cores'], ['threads', '스레드 수', 'threads']],
    gpu: [['maker', '제조사'], ['chipMaker', '칩셋 제조사'], ['series', '제품 시리즈', 'series'], ['chip', '칩셋', 'chip'], ['memory', '메모리 용량', 'memory']]
  };

  GP.parts = { classify: classify, ROWS: ROWS };
})();
