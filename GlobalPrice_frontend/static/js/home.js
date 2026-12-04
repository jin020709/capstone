/* 홈: 카테고리 · 인기 검색어 · 행사 · 인기 상품 (계산기는 calc.html 로 옮김) */
(function () {
  var U = GP.ui, P = GP.price;

  function periodText(e) {
    if (!e.start) return '[일정 확인]';
    return U.fmtDay(e.start).replace('.', '. ') + ' ~ ' + U.fmtDay(e.end).replace('.', '. ');
  }

  function renderLoginBox() {
    var user = GP.api.me();
    U.$('#loginBox').innerHTML = user
      ? '<p style="margin:0 0 10px;font-size:14px"><b>' + U.esc(user.nickname) + '</b>님, 관심 상품 가격을 확인해 보세요.</p><a class="btn btn-primary" style="width:100%" href="mypage.html">마이페이지</a>'
      : '<p style="margin:0 0 10px;font-size:14px;line-height:1.6">로그인하고 관심 상품 가격 하락 알림을 받아보세요.</p><a class="btn btn-primary" style="width:100%" href="login.html">로그인</a>' +
        '<p class="small" style="text-align:center;margin:10px 0 0"><a href="signup.html">회원가입</a></p>';
  }

  function productCard(p) {
    var strike = p.bestNormalTotal > p.bestTotal ? '<span class="price-strike">' + P.won(p.bestNormalTotal) + '</span>' : '';
    var badge = (p.badges || []).length ? '<span class="badge badge-event" style="align-self:flex-start">' + U.esc(p.badges[0]) + '</span>' : '';
    return '<a class="card product-card" href="detail.html?id=' + p.id + '">' +
      '<div class="thumb">' + (p.imageUrl ? '<img src="' + U.esc(p.imageUrl) + '" alt="">' : '[상품 이미지]') + '</div>' +
      '<div class="body">' + badge +
        '<span class="name">' + U.esc(p.name) + '</span>' +
        '<span class="small muted">판매처 ' + p.offerCount + '곳 · 최저 ' + U.esc(p.bestStore) + '</span>' +
        '<span style="display:flex;align-items:baseline;gap:8px;margin-top:4px"><span class="price" style="font-size:20px">' + P.won(p.bestTotal) + '</span>' + strike + '</span>' +
      '</div></a>';
  }

  // config.js STORES 에 있는 (= 실제로 검색되는) 쇼핑몰인지
  function known(storeId) {
    return (GP.config.STORES || []).some(function (s) { return s.id === storeId; });
  }

  function loadHome() {
    GP.api.getHome().then(function (d) {
      U.$('#catMenu').innerHTML = d.categories.map(function (c) {
        return '<a href="search.html?q=' + encodeURIComponent(c.split(' · ')[0]) + '">' + U.esc(c) + '<span aria-hidden="true">›</span></a>';
      }).join('');
      U.$('#hotList').innerHTML = d.hotKeywords.map(function (k, i) {
        return '<li><a href="search.html?q=' + encodeURIComponent(k) + '"><b>' + (i + 1) + '</b>' + U.esc(k) + '</a></li>';
      }).join('');
      var hot = d.hotKeywords || [], first = hot[0] || '';
      // 히어로 버튼: 예시 검색어(러닝화) 대신 서버가 준 첫 인기 검색어로
      var heroBtn = U.$('#heroSearch');
      if (heroBtn && first) { heroBtn.href = 'search.html?q=' + encodeURIComponent(first); if (!GP.config.USE_MOCK) heroBtn.textContent = "'" + first + "' 최저가 보기"; }
      var events = d.events || [];
      U.$('#eventList').innerHTML = events.length ? events.map(function (e) {
        // 행사 카드: 목업은 예시 검색으로, 실제 서버는 쇼핑몰 행사 페이지(url)가 있으면 새 탭으로, 없으면 그 쇼핑몰 행사 상품 검색
        var live = !GP.config.USE_MOCK;
        // 검색어: 행사 이름에 카테고리(PC부품 등)가 있으면 그걸로, 없으면 첫 인기 검색어
        var q = eventQuery(e, d.categories || [], first);
        var href = !live ? 'search.html?q=' + encodeURIComponent(q || '러닝화') + '&benefits=event'
          : (e.url && /^https?:\/\//.test(e.url) ? e.url : 'search.html?q=' + encodeURIComponent(q) + '&benefits=event' + (known(e.storeId) ? '&stores=' + encodeURIComponent(e.storeId) : ''));
        var ext = live && href.indexOf('http') === 0 ? ' target="_blank" rel="noopener"' : '';
        return '<div class="card event-card"><a class="event-link" href="' + U.esc(href) + '"' + ext + '>' +
          '<div style="display:flex;gap:10px;align-items:center">' + (e.mark ? '<span class="mark">' + U.esc(e.mark) + '</span>' : '') +
          '<div><div class="small muted">' + U.esc(e.storeName) + '</div><div style="font-size:17px;font-weight:900">' + U.esc(e.name) + '</div></div></div>' +
          '<span class="period">' + periodText(e) + '</span>' +
          (e.benefit ? '<span style="font-size:13px;line-height:1.6">' + U.esc(e.benefit) + '</span>' : '') +
          (e.tag ? '<span class="chip" style="align-self:flex-start;font-size:12px">' + U.esc(e.tag) + '</span>' : '') + '</a>' +
          U.eventAlerts.buttonsHTML(e) + '</div>';
      }).join('') : U.stateHTML('empty', '이번 달에 등록된 행사가 아직 없어요.');
      // 많이 찾는 상품: 서버가 부속품은 빼 주지만 티셔츠 · 머그컵 · 열쇠고리 같은 굿즈가 남아서 화면에서 한 번 더 거름
      var popular = (d.popular || []).filter(function (p) { return p && p.bestTotal != null && !NOT_GOODS.test(p.name || ''); }).slice(0, 8);
      U.$('#popularSection').classList.toggle('hidden', !popular.length);
      U.$('#popularList').innerHTML = popular.map(productCard).join('');
    }).catch(function (e) {
      U.$('#eventList').innerHTML = U.errorHTML(e, 'homeRetry');
      var r = U.$('#homeRetry'); if (r) r.addEventListener('click', loadHome);
    });
  }

  var NOT_GOODS = /t-?shirt|티셔츠|\bmug\b|tasse|머그|magnet|자석|keychain|key\s*chain|porte-cl|열쇠고리|sticker|스티커|poster|포스터|patent\s*print|wall\s*art|ornament|jewel|earring|necklace|cufflink|\bgift\b|baffle|anti-?sag|support\s*bracket|holder|nvlink|sli\s*bridge|riser|cable|케이블/i;

  // 행사 카드 검색어: 행사 이름 · 혜택에 카테고리 이름이 들어 있으면 그 카테고리로 (예: '연말 PC부품 쿠폰' → PC부품)
  function eventQuery(e, cats, fallback) {
    var text = (e.name || '') + ' ' + (e.benefit || '') + ' ' + (e.tag || '');
    for (var i = 0; i < cats.length; i++) {
      var c = String(cats[i]).split(' · ')[0];
      if (c && text.indexOf(c) > -1) return c;
    }
    return fallback;
  }

  document.addEventListener('DOMContentLoaded', function () {
    var m = U.$('#heroMonth');
    if (m) m.textContent = (new Date().getMonth() + 1) + '월 직구 시즌';
    renderLoginBox();
    GP.api.ready.then(renderLoginBox); // 서버 세션 확인 후 다시 그림
    loadHome();
    // 행사 알림 버튼: 로그인 확인 → 이미 건 알림 불러와서 버튼 상태 맞춤
    U.eventAlerts.bind();
    GP.api.ready.then(U.eventAlerts.load).then(function () { U.$all('.ev-alert-btn').forEach(U.eventAlerts.paint); });
  });
})();
