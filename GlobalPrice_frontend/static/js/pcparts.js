/* CPU · 그래픽카드 분류 (다나와식 제조사 · 세대 · 등급 태그)
   상품명만 보고 판정함. 서버가 facetGroups 를 보내 주기 전까지 화면에서 쓰는 임시 분류.
   GP.parts.classify(name) → { kind: 'cpu' | 'gpu', tags: { maker, gen, tier, chip } } 또는 null */
(function () {
  var GP = window.GP = window.GP || {};

  // 액세서리 · 완제품 · 중고는 분류하지 않음 (쿨러 · 노트북 · 본체 등)
  var NOT_PART = /cooler|쿨러|fan\b|thermal|paste|bracket|holder|backplate|riser|cable|laptop|notebook|노트북|desktop\s*pc|gaming\s*pc|완제품|본체|mini\s*pc|used|중고|refurb/i;

  function cpu(n) {
    var m, maker, gen, tier, sortGen = 0, sortTier = 0;
    if ((m = n.match(/core\s*ultra\s*([579])\s*-?\s*(\d)(\d{2})/i))) {
      maker = 'Intel';
      sortGen = 200 + Number(m[2]);
      gen = '코어 울트라 ' + m[2] + (m[2] === '2' ? ' (애로우레이크)' : ' (메테오레이크)');
      tier = '코어 울트라 ' + m[1]; sortTier = Number(m[1]);
    } else if ((m = n.match(/\bi([3579])\s*-?\s*(\d{4,5})/i))) {
      maker = 'Intel';
      var g = m[2].length === 5 ? Number(m[2].slice(0, 2)) : Number(m[2][0]);
      sortGen = 100 + g; gen = g + '세대';
      tier = '코어 i' + m[1]; sortTier = Number(m[1]);
    } else if ((m = n.match(/ryzen\s*([3579])\s*(?:pro\s*)?(\d)(\d{3})/i)) || (m = n.match(/라이젠\s*([3579])\s*(\d)(\d{3})/))) {
      maker = 'AMD';
      var s = Number(m[2]);
      var zen = { 9: 'Zen5', 8: 'Zen4 APU', 7: 'Zen4', 5: 'Zen3', 3: 'Zen2' }[s];
      sortGen = 300 + s; gen = '라이젠 ' + s + '000' + (zen ? ' (' + zen + ')' : '');
      tier = '라이젠 ' + m[1]; sortTier = Number(m[1]);
    } else return null;
    return { kind: 'cpu', tags: { maker: maker, gen: gen, tier: tier }, sort: { gen: sortGen, tier: sortTier } };
  }

  function gpu(n) {
    var m, maker, gen, num, chip, sortGen;
    if ((m = n.match(/\b(rtx|gtx)\s*-?\s*(\d{4})\s*(ti\s*super|ti|super)?/i))) {
      maker = 'NVIDIA'; num = m[2];
      gen = m[1].toUpperCase() + ' ' + num.slice(0, 2) + ' 시리즈';
      chip = m[1].toUpperCase() + ' ' + num + (m[3] ? ' ' + m[3].replace(/\s+/g, ' ').replace(/ti/i, 'Ti').replace(/super/i, 'SUPER') : '');
      sortGen = Number(num.slice(0, 2));
    } else if ((m = n.match(/\brx\s*-?\s*(\d{4})\s*(xtx|xt|gre)?/i))) {
      maker = 'AMD'; num = m[1];
      gen = 'RX ' + num[0] + '000 시리즈';
      chip = 'RX ' + num + (m[2] ? ' ' + m[2].toUpperCase() : '');
      sortGen = Number(num[0]) * 10;
    } else if ((m = n.match(/\barc\s*([ab])(\d{3})/i))) {
      maker = 'Intel'; num = m[2];
      gen = 'Arc ' + m[1].toUpperCase() + ' 시리즈';
      chip = 'Arc ' + m[1].toUpperCase() + num;
      sortGen = m[1].toUpperCase() === 'B' ? 2 : 1;
      // Arc 는 B580 = 보급형 상위 정도라 60급으로 묶음
      return { kind: 'gpu', tags: { maker: maker, gen: gen, tier: Number(num[0]) >= 7 ? '70급 (중상급)' : '60급 (보급형)', chip: chip }, sort: { gen: sortGen, tier: Number(num) } };
    } else return null;
    // 등급: 모델 번호 끝 두 자리 (5070 → 70, 9070 → 70)
    var t = Number(num.slice(2));
    var tier = t >= 90 ? '90급 (최상급)' : t >= 80 ? '80급 (상급)' : t >= 70 ? '70급 (중상급)' : t >= 60 ? '60급 (보급형)' : '50급 이하 (입문)';
    return { kind: 'gpu', tags: { maker: maker, gen: gen, tier: tier, chip: chip }, sort: { gen: sortGen, tier: t } };
  }

  function classify(name) {
    var n = String(name || '');
    if (NOT_PART.test(n)) return null;
    return gpu(n) || cpu(n);
  }

  // 필터 줄 정의: [태그 키, 이름]
  var ROWS = {
    cpu: [['maker', '제조사'], ['gen', '세대'], ['tier', '등급']],
    gpu: [['maker', '칩셋 제조사'], ['gen', '세대'], ['tier', '등급'], ['chip', '칩셋']]
  };

  GP.parts = { classify: classify, ROWS: ROWS };
})();
