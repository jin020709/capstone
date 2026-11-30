/* 홈: 카테고리 · 인기 검색어 · 행사 · 인기 상품 · 계산기 */
(function () {
  var U = GP.ui, P = GP.price;

  function periodText(e) {
    if (!e.start) return '[일정 확인]';
    return U.fmtDay(e.start).replace('.', '. ') + ' ~ ' + U.fmtDay(e.end).replace('.', '. ');
  }

  function productCard(p) {
    var strike = p.bestNormalTotal > p.bestTotal ? '<span class="price-strike">' + P.won(p.bestNormalTotal) + '</span>' : '';
    var badge = (p.badges || []).length ? '<span class="badge badge-event">' + U.esc(p.badges[0]) + '</span>' : '';
    return '<a class="card product-card" href="detail.html?id=' + p.id + '">' +
      '<div class="thumb">' + (p.imageUrl ? '<img src="' + U.esc(p.imageUrl) + '" alt="">' : '') + '</div>' +
      '<div class="body">' + badge +
        '<span class="name">' + U.esc(p.name) + '</span>' +
        '<span class="small muted">판매처 ' + p.offerCount + '곳 · 최저 ' + U.esc(p.bestStore) + '</span>' +
        '<span class="product-price"><span class="price">' + P.won(p.bestTotal) + '</span>' + strike + '</span>' +
      '</div></a>';
  }

  // config.js STORES 에 있는 (= 실제로 검색되는) 쇼핑몰인지
  function known(storeId) {
    return (GP.config.STORES || []).some(function (s) { return s.id === storeId; });
  }

  function loadHome() {
    GP.api.getHome().then(function (d) {
      // 인기 검색어: 오른쪽 열 순위 목록 (다나와 '인기 키워드')
      U.$('#hotList').innerHTML = d.hotKeywords.map(function (k, i) {
        return '<li><a href="search.html?q=' + encodeURIComponent(k) + '"><b>' + (i + 1) + '</b><span>' + U.esc(k) + '</span></a></li>';
      }).join('');
      var hot = d.hotKeywords || [], first = hot[0] || '';
      // 행사 · 쿠폰: 다나와 '쇼핑몰별 최저가' 표처럼 한 줄에 쇼핑몰 · 혜택 · 기간만 (KREAM 혜택 줄처럼 꾸밈 없이)
      //   끝난 행사는 빼고, 진행 중 → 시작 전 순, 같은 단계는 마감 가까운 순
      var today = U.eventAlerts.today();
      var phase = function (e) { var s = (e.start || '').slice(0, 10), en = (e.end || '').slice(0, 10); return en && en < today ? 2 : s && s > today ? 1 : 0; };
      var events = (d.events || []).filter(function (e) { return phase(e) < 2; }).sort(function (a, b) {
        return phase(a) - phase(b) || String(a.end || '').localeCompare(String(b.end || ''));
      });
      // 혜택 문구에서 '할인되는 양'만 빨갛게: "$200 이상 $15 할인" → $15 할인, "$50 이상 10% (최대 $10)" → 10%
      //   (최소 구매 금액 '$200 이상'이 빨개지면 안 됨)
      var benefitHTML = function (t) {
        t = String(t || '');
        var m = t.match(/([$€£¥]?[\d][\d,.]*%?\s*(?:할인|적립|OFF|off))/) || t.match(/([\d][\d,.]*%)/);
        if (!m) return U.esc(t);
        var i = t.indexOf(m[1]);
        return U.esc(t.slice(0, i)) + '<em>' + U.esc(m[1]) + '</em>' + U.esc(t.slice(i + m[1].length));
      };
      U.$('#eventList').innerHTML = events.length ? '<ul class="benefit-list">' + events.map(function (e) {
        // 목업은 예시 검색으로, 실제 서버는 쇼핑몰 행사 페이지(url)가 있으면 새 탭으로, 없으면 그 쇼핑몰 행사 상품 검색
        var live = !GP.config.USE_MOCK;
        var href = !live ? 'search.html?q=' + encodeURIComponent(first || '러닝화') + '&benefits=event'
          : (e.url && /^https?:\/\//.test(e.url) ? e.url : 'search.html?q=' + encodeURIComponent(first) + '&benefits=event' + (known(e.storeId) ? '&stores=' + encodeURIComponent(e.storeId) : ''));
        var ext = live && href.indexOf('http') === 0 ? ' target="_blank" rel="noopener"' : '';
        var when = phase(e) === 1 ? U.fmtDay(e.start) + ' 시작' : (e.end ? U.fmtDay(e.end) + ' 마감' : '');
        return '<li class="benefit-row">' +
          '<a href="' + U.esc(href) + '"' + ext + '>' +
            '<span class="b-store">' + U.esc(e.storeName) + '</span>' +
            '<span class="b-main"><span class="b-benefit">' + benefitHTML(e.benefit || e.name) + '</span><span class="b-name">' + U.esc(e.name) + '</span></span>' +
            '<span class="b-when">' + U.esc(when) + '</span>' +
          '</a>' + U.eventAlerts.buttonsHTML(e) +
        '</li>';
      }).join('') + '</ul>' : U.stateHTML('empty', '이번 달에 진행 중인 행사가 없어요.');
      // 인기 상품은 1차 범위 밖이라 서버가 빈 배열을 줌 → 빈 제목만 남지 않게 영역을 숨김
      var popular = d.popular || [];
      U.$('#popularSection').classList.toggle('hidden', !popular.length);
      U.$('#popularList').innerHTML = popular.map(productCard).join('');
    }).catch(function (e) {
      U.$('#popularList').innerHTML = U.errorHTML(e, 'homeRetry');
      var r = U.$('#homeRetry'); if (r) r.addEventListener('click', loadHome);
    });
  }

  // 오른쪽 열 '오늘의 환율' (다나와 오른쪽 정보 상자처럼 줄만)
  function renderStats() {
    var r = GP.rates, box = U.$('#rateList');
    if (!box || !r || !r.rates) return;
    var map = r.rates, fmt = function (v) { return Number(v).toLocaleString('ko-KR', { minimumFractionDigits: 2, maximumFractionDigits: 2 }); };
    box.innerHTML = ['USD', 'JPY', 'EUR', 'CNY', 'GBP'].filter(function (c) { return map[c] != null; }).map(function (c) {
      return '<div><dt>' + (c === 'JPY' ? 'JPY 100' : c) + '</dt><dd>' + fmt(c === 'JPY' ? map.JPY * 100 : map[c]) + '</dd></div>';
    }).join('');
    var stores = GP.config.USE_MOCK ? Object.keys(GP.mock.stores || {}).length : (GP.config.STORES || []).length;
    U.$('#rateNote').textContent = [U.rateBasis(r), r.source, stores ? '쇼핑몰 ' + stores + '곳 비교' : null].filter(Boolean).join(' · ');
  }

  // 계산기 통화: 서버에 환율이 있는 통화만 (없는 통화를 고르면 계산이 안 되므로)
  function syncCurrencies() {
    var rates = GP.rates && GP.rates.rates;
    if (!rates) return;
    var sel = U.$('#calcForm').currency, ok = false;
    U.$all('option', sel).forEach(function (o) { var has = rates[o.value] != null; o.disabled = !has; o.hidden = !has; if (has && o.value === sel.value) ok = true; });
    if (!ok) { var firstOk = U.$all('option', sel).filter(function (o) { return !o.disabled; })[0]; if (firstOk) sel.value = firstOk.value; }
  }

  function runCalc() {
    var f = U.$('#calcForm');
    var rates = (GP.rates || GP.mock.exchangeRates).rates;
    if (rates[f.currency.value] == null || rates.USD == null) {
      U.$('#calcResult').innerHTML = U.stateHTML('empty', '이 통화의 환율 정보가 아직 없어 계산할 수 없어요.');
      return;
    }
    var r = P.calcQuick({
      price: f.price.value, currency: f.currency.value, shipping: f.shipping.value,
      coupon: f.coupon.value, category: f.category.value
    }, rates);
    var limit = '$' + r.exemptionUsd, pt = P.parts(r);
    U.$('#calcResult').innerHTML =
      '<div class="row"><span class="muted">상품가 − 쿠폰 (원화)</span><b>' + P.won(pt.item) + '</b></div>' +
      '<div class="row"><span class="muted">배송비</span><b>' + P.won(pt.ship) + '</b></div>' +
      '<div class="row"><span class="muted">관세 · 부가세</span><b>' + P.won(pt.tax) + '</b></div>' +
      '<div class="row"><span class="muted">해외결제 수수료</span><b>' + P.won(pt.fee) + '</b></div>' +
      '<div class="total"><span>예상 구매비용</span><strong>' + P.won(r.totalAmountKrw) + '</strong></div>' +
      '<div class="calc-verdict ' + (r.taxed ? 'is-taxed' : 'is-free') + '">' +
      (r.taxed ? '면세 기준(' + limit + ')을 넘어 관세 · 부가세가 붙어요' : '면세 기준(' + limit + ') 이하라 관세 · 부가세가 없어요') + '</div>';
  }

  document.addEventListener('DOMContentLoaded', function () {
    loadHome();
    // 행사 알림 버튼: 로그인 확인 → 이미 건 알림 불러와서 버튼 상태 맞춤
    U.eventAlerts.bind();
    GP.api.ready.then(U.eventAlerts.load).then(function () { U.$all('.ev-alert-btn').forEach(U.eventAlerts.paint); });
    U.$('#calcForm').addEventListener('input', runCalc);
    runCalc();
    renderStats();
    document.addEventListener('gp:rates', function () { syncCurrencies(); runCalc(); renderStats(); }); // 실제 환율이 오면 다시 계산
  });
})();
