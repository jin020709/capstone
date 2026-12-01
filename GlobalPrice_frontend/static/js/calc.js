/* 예상 구매비용 계산기 (calc.html) — 메인 하단에 있던 것을 별도 탭으로 옮김 */
(function () {
  var U = GP.ui, P = GP.price;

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
      '<div class="total"><span style="font-weight:700">예상 구매비용</span><strong>' + P.won(r.totalAmountKrw) + '</strong></div>' +
      '<div class="small" style="font-weight:700;color:' + (r.taxed ? 'var(--discount)' : 'var(--primary)') + '">' +
      (r.taxed ? '면세 기준(' + limit + ')을 넘어 관세 · 부가세가 붙어요' : '면세 기준(' + limit + ') 이하라 관세 · 부가세가 없어요') + '</div>';
  }

  document.addEventListener('DOMContentLoaded', function () {
    U.$('#calcForm').addEventListener('input', runCalc);
    runCalc();
    document.addEventListener('gp:rates', function () { syncCurrencies(); runCalc(); }); // 실제 환율이 오면 다시 계산
  });
})();
