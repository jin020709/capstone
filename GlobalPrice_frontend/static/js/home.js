/* 홈: 카테고리 · 인기 검색어 · 인기 상품 · 행사 (계산기는 calc.html 로 옮김)
   화면 구성은 다나와(상단 3단) + G마켓(순위 상품 줄) + 11번가(카테고리 동그라미) 참고 */
(function () {
  var U = GP.ui, P = GP.price;

  // 카테고리 이름 → 아이콘 (없으면 쇼핑백)
  var SV = function (d) { return '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">' + d + '</svg>'; };
  var CAT_ICONS = [
    [/스마트폰|휴대폰|폰/, SV('<rect x="7" y="2.5" width="10" height="19" rx="2"/><path d="M11 18.5h2"/>')],
    [/노트북|디지털|가전/, SV('<rect x="4" y="5" width="16" height="11" rx="1"/><path d="M2 19h20"/>')],
    [/태블릿/, SV('<rect x="4" y="2.5" width="16" height="19" rx="1.5"/><path d="M11 18.5h2"/>')],
    [/이어폰|헤드폰|음향/, SV('<path d="M4 15v-3a8 8 0 0 1 16 0v3"/><rect x="3" y="14" width="4" height="6" rx="1"/><rect x="17" y="14" width="4" height="6" rx="1"/>')],
    [/워치|시계/, SV('<rect x="6" y="6" width="12" height="12" rx="3"/><path d="M9 6V2h6v4M9 18v4h6v-4"/>')],
    [/CPU|cpu/, SV('<rect x="6" y="6" width="12" height="12"/><rect x="9.5" y="9.5" width="5" height="5"/><path d="M9 3v3M15 3v3M9 18v3M15 18v3M3 9h3M3 15h3M18 9h3M18 15h3"/>')],
    [/그래픽|GPU|gpu/, SV('<rect x="2" y="6" width="20" height="11" rx="1"/><circle cx="9" cy="11.5" r="3"/><circle cx="16" cy="11.5" r="3"/><path d="M5 17v2"/>')],
    [/게임/, SV('<rect x="2" y="7" width="20" height="10" rx="3"/><path d="M7 10v4M5 12h4"/><path d="M16 11h.01M18 13h.01"/>')],
    [/카메라/, SV('<rect x="2.5" y="7" width="19" height="13" rx="1.5"/><circle cx="12" cy="13.5" r="3.5"/><path d="M8 7l1.5-3h5L16 7"/>')],
    [/패션|신발|의류/, SV('<path d="M3 16.5c0-1 .5-2 2-2.3l4-1L11 9l2 .5c.8 2 2.6 3 5 3.3 1.8.2 3 1.4 3 3v1.7H3z"/><path d="M3 18.5h18"/>')],
    [/뷰티|향수|화장/, SV('<rect x="7" y="9" width="10" height="12" rx="2"/><path d="M10 9V6h4v3M12 3v3"/>')],
    [/건강|영양|비타민/, SV('<rect x="3" y="9" width="18" height="6" rx="3" transform="rotate(-45 12 12)"/><path d="M9.5 9.5l5 5"/>')],
    [/생활|주방|리빙/, SV('<path d="M3 11l9-7 9 7"/><path d="M5 10v10h14V10"/>')],
    [/스포츠|캠핑|아웃도어/, SV('<path d="M12 4L3 20h18z"/><path d="M12 4l-3 16M12 4l3 16"/>')],
    [/완구|키즈|장난감/, SV('<rect x="4" y="11" width="7" height="9" rx="1"/><rect x="13" y="11" width="7" height="9" rx="1"/><rect x="8.5" y="3" width="7" height="8" rx="1"/>')]
  ];
  var BAG = SV('<path d="M5 8h14l-1 13H6z"/><path d="M9 8V6a3 3 0 0 1 6 0v2"/>');
  function catIcon(name) {
    for (var i = 0; i < CAT_ICONS.length; i++) if (CAT_ICONS[i][0].test(name)) return CAT_ICONS[i][1];
    return BAG;
  }
  function catHref(c) { return 'search.html?q=' + encodeURIComponent(c.split(' · ')[0]); }

  function periodText(e) {
    if (!e.start) return '[일정 확인]';
    return U.fmtDay(e.start).replace('.', '. ') + ' ~ ' + U.fmtDay(e.end).replace('.', '. ');
  }
  // 행사 상태: 진행중 · 예정 · 종료
  function eventState(e) {
    if (!e.start) return '';
    var now = Date.now(), s = new Date(e.start).getTime(), en = e.end ? new Date(e.end).getTime() : Infinity;
    if (isNaN(s)) return '';
    return now < s ? '예정' : now > en ? '종료' : '진행중';
  }

  function renderLoginBox() {
    var user = GP.api.me();
    U.$('#loginBox').innerHTML = user
      ? '<p><b>' + U.esc(user.nickname) + '</b>님, 관심 상품 가격을 확인해 보세요.</p><a class="btn btn-primary" href="mypage.html">마이페이지</a>'
      : '<p>관심 상품 가격이 내려가면 알려드려요.</p><a class="btn btn-primary" href="login.html">로그인</a>' +
        '<div class="hm-login-sub"><a href="signup.html">회원가입</a></div>';
  }

  // 인기 상품 카드: 순위 번호 · 사진 · 할인율 + 예상 구매비용 · 최저 판매처
  function productCard(p, i) {
    var off = p.bestNormalTotal > p.bestTotal ? Math.round((1 - p.bestTotal / p.bestNormalTotal) * 100) : 0;
    return '<a class="hm-pc" href="detail.html?id=' + p.id + '">' +
      '<span class="hm-img">' + (p.imageUrl ? '<img src="' + U.esc(p.imageUrl) + '" alt="" loading="lazy" referrerpolicy="no-referrer">' : catIcon(p.categoryName || p.name || '')) +
        '<span class="hm-rank">' + (i + 1) + '</span>' + ((p.badges || []).length ? '<span class="hm-tag">' + U.esc(p.badges[0]) + '</span>' : '') + '</span>' +
      '<span class="hm-nm">' + U.esc(p.name) + '</span>' +
      '<span class="hm-lb">예상 구매비용' + (off ? '<s>' + P.won(p.bestNormalTotal) + '</s>' : '') + '</span>' +
      '<span class="hm-pr">' + (off >= 1 ? '<b class="off">' + off + '%</b>' : '') + '<b>' + P.won(p.bestTotal) + '</b></span>' +
      '<span class="hm-meta">최저 ' + U.esc(p.bestStore || '') + '</span>' +
      '<span class="hm-meta2">판매처 ' + (p.offerCount || 0) + '곳 · 관부가세 포함</span></a>';
  }

  // config.js STORES 에 있는 (= 실제로 검색되는) 쇼핑몰인지
  function known(storeId) {
    return (GP.config.STORES || []).some(function (s) { return s.id === storeId; });
  }

  function eventCard(e, first) {
    // 목업은 예시 검색으로, 실제 서버는 쇼핑몰 행사 페이지(url)가 있으면 새 탭으로, 없으면 그 쇼핑몰 행사 상품 검색
    var live = !GP.config.USE_MOCK;
    var href = !live ? 'search.html?q=' + encodeURIComponent(first || '러닝화') + '&benefits=event'
      : (e.url && /^https?:\/\//.test(e.url) ? e.url : 'search.html?q=' + encodeURIComponent(first) + '&benefits=event' + (known(e.storeId) ? '&stores=' + encodeURIComponent(e.storeId) : ''));
    var ext = live && href.indexOf('http') === 0 ? ' target="_blank" rel="noopener"' : '';
    var st = eventState(e);
    return '<div class="hm-evc event-card"><a class="event-link" href="' + U.esc(href) + '"' + ext + '>' +
      (st ? '<i class="hm-st' + (st === '진행중' ? ' on' : '') + '">' + st + '</i>' : '') +
      '<span class="hm-ev-store">' + (e.mark ? '<span class="mark">' + U.esc(e.mark) + '</span>' : '') + U.esc(e.storeName) + '</span>' +
      '<b class="hm-ev-name">' + U.esc(e.name) + '</b>' +
      '<span class="period">' + periodText(e) + '</span>' +
      (e.benefit ? '<span class="hm-ev-benefit">' + U.esc(e.benefit) + '</span>' : '') +
      (e.tag ? '<span class="chip" style="align-self:flex-start;font-size:12px">' + U.esc(e.tag) + '</span>' : '') + '</a>' +
      U.eventAlerts.buttonsHTML(e) + '</div>';
  }

  function loadHome() {
    GP.api.getHome().then(function (d) {
      var cats = d.categories || [];
      U.$('#catMenu').innerHTML = cats.map(function (c) {
        return '<a href="' + catHref(c) + '">' + catIcon(c) + '<span>' + U.esc(c) + '</span></a>';
      }).join('');
      U.$('#catCircles').innerHTML = cats.map(function (c) {
        return '<a href="' + catHref(c) + '"><span class="ic">' + catIcon(c) + '</span>' + U.esc(c) + '</a>';
      }).join('');
      U.$('#catCircles').classList.toggle('hidden', !cats.length);

      var hot = d.hotKeywords || [], first = hot[0] || '';
      U.$('#hotList').innerHTML = hot.map(function (k, i) {
        return '<li><a href="search.html?q=' + encodeURIComponent(k) + '"><b>' + (i + 1) + '</b><span>' + U.esc(k) + '</span></a></li>';
      }).join('');
      // 히어로 버튼: 예시 검색어 대신 서버가 준 첫 인기 검색어로
      var heroBtn = U.$('#heroSearch');
      if (heroBtn && first) { heroBtn.href = 'search.html?q=' + encodeURIComponent(first); if (!GP.config.USE_MOCK) heroBtn.textContent = "'" + first + "' 최저가 보기"; }
      var gc = U.$('#guideCoupon');
      if (gc && first) gc.href = 'search.html?q=' + encodeURIComponent(first) + '&benefits=event';

      // 진행중 → 예정 → 종료 순서 (같은 상태 안에서는 서버 순서 유지)
      var RANK = { '진행중': 0, '예정': 1, '': 2, '종료': 3 };
      var events = (d.events || []).map(function (e, i) { return { e: e, i: i }; })
        .sort(function (a, b) { return RANK[eventState(a.e)] - RANK[eventState(b.e)] || a.i - b.i; }).map(function (x) { return x.e; });
      U.$('#eventList').innerHTML = events.length ? events.map(function (e) { return eventCard(e, first); }).join('')
        : U.stateHTML('empty', '이번 달에 등록된 행사가 아직 없어요.');
      U.$all('#eventList .ev-alert-btn').forEach(U.eventAlerts.paint);

      // 인기 상품: 서버가 아직 빈 배열을 주면 같은 자리에 인기 검색어 바로가기
      var popular = d.popular || [];
      U.$('#popularSection').classList.toggle('hidden', !popular.length);
      U.$('#popularList').innerHTML = popular.map(productCard).join('');
      U.$('#keywordSection').classList.toggle('hidden', !!popular.length || !hot.length);
      U.$('#keywordTiles').innerHTML = hot.map(function (k, i) {
        return '<a href="search.html?q=' + encodeURIComponent(k) + '"><b>' + (i + 1) + '</b><span>' + U.esc(k) + '</span><em>최저가 비교 ›</em></a>';
      }).join('');
    }).catch(function (e) {
      U.$('#popularSection').classList.remove('hidden');
      U.$('#popularList').innerHTML = U.errorHTML(e, 'homeRetry');
      var r = U.$('#homeRetry'); if (r) r.addEventListener('click', loadHome);
    });
  }

  function paintRate(r) {
    var el = U.$('#stripRate'), usd = r && r.rates && r.rates.USD;
    if (el && usd != null) el.textContent = 'USD ' + Math.round(usd).toLocaleString('ko-KR') + '원';
  }

  document.addEventListener('DOMContentLoaded', function () {
    var m = U.$('#heroMonth');
    if (m) m.textContent = (new Date().getMonth() + 1) + '월 직구 시즌';
    renderLoginBox();
    GP.api.ready.then(renderLoginBox); // 서버 세션 확인 후 다시 그림
    loadHome();
    paintRate(GP.rates);
    document.addEventListener('gp:rates', function (e) { paintRate(e.detail); });
    // 인기 상품 줄 좌우 넘기기
    U.$all('.hm-arrow').forEach(function (b) {
      b.addEventListener('click', function () {
        var t = U.$('#popularList');
        t.scrollBy({ left: Number(b.dataset.scroll) * t.clientWidth * 0.8, behavior: 'smooth' });
      });
    });
    // 행사 알림 버튼: 로그인 확인 → 이미 건 알림 불러와서 버튼 상태 맞춤
    U.eventAlerts.bind();
    GP.api.ready.then(U.eventAlerts.load).then(function () { U.$all('.ev-alert-btn').forEach(U.eventAlerts.paint); });
  });
})();
