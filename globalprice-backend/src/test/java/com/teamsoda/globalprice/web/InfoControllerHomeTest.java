package com.teamsoda.globalprice.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.teamsoda.globalprice.catalog.OfferPricer;
import com.teamsoda.globalprice.catalog.ViewFactory;
import com.teamsoda.globalprice.catalog.Views.EventView;
import com.teamsoda.globalprice.pricing.PricingModels.EventType;
import com.teamsoda.globalprice.pricing.PricingModels.FxTable;
import com.teamsoda.globalprice.pricing.PricingModels.StoreEvent;
import com.teamsoda.globalprice.pricing.RuleRepository;
import com.teamsoda.globalprice.rate.ExchangeRateService;
import com.teamsoda.globalprice.support.TestProps;

/** GET /api/home 행사: 오늘 ~ 30일 뒤와 겹치는 행사, 없으면 가장 가까운 예정 행사 1건 */
class InfoControllerHomeTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 3, 14, 25, 10);
    private static final LocalDateTime TODAY = LocalDateTime.of(2026, 12, 3, 0, 0, 0);
    private static final LocalDateTime WINDOW_END = LocalDateTime.of(2027, 1, 2, 23, 59, 59);

    private final RuleRepository rules = mock(RuleRepository.class);
    private final OfferPricer pricer = mock(OfferPricer.class);
    private final ViewFactory views = mock(ViewFactory.class);
    private final com.teamsoda.globalprice.catalog.PopularProducts popular =
            mock(com.teamsoda.globalprice.catalog.PopularProducts.class);
    private InfoController controller;

    @BeforeEach
    void setUp() {
        when(pricer.context()).thenReturn(new OfferPricer.Context(new FxTable(Map.of()), null, Map.of(), NOW));
        when(rules.categoryNames()).thenReturn(List.of("PC부품"));
        when(views.event(any(), anyMap())).thenAnswer(inv -> view(inv.getArgument(0)));
        controller = new InfoController(mock(ExchangeRateService.class), rules, pricer, views,
                TestProps.props("http://localhost", Duration.ofSeconds(1)), popular);
    }

    @Test
    void events_overlappingTodayToThirtyDaysLater() {
        StoreEvent ongoing = event(1, "진행 중", TODAY.minusDays(5), TODAY.plusDays(2));
        StoreEvent upcoming = event(2, "곧 시작", TODAY.plusDays(20), TODAY.plusDays(40));
        when(rules.activeEventsOverlapping(TODAY, WINDOW_END)).thenReturn(List.of(ongoing, upcoming));

        var res = controller.home();

        assertThat(res.events()).extracting(EventView::name).containsExactly("진행 중", "곧 시작");
        assertThat(res.monthlyEvents()).isEqualTo(res.events());
        verify(rules, never()).nextActiveEventStartingFrom(any());
    }

    @Test
    void noEventsInWindow_sendsNearestUpcomingEvent() {
        when(rules.activeEventsOverlapping(TODAY, WINDOW_END)).thenReturn(List.of());
        when(rules.nextActiveEventStartingFrom(TODAY))
                .thenReturn(Optional.of(event(7, "설 세일", TODAY.plusDays(60), TODAY.plusDays(67))));

        var res = controller.home();

        assertThat(res.events()).extracting(EventView::name).containsExactly("설 세일");
        assertThat(res.monthlyEvents()).isEqualTo(res.events());
    }

    @Test
    void noEventsAtAll_sendsEmptyList() {
        when(rules.activeEventsOverlapping(TODAY, WINDOW_END)).thenReturn(List.of());
        when(rules.nextActiveEventStartingFrom(TODAY)).thenReturn(Optional.empty());

        var res = controller.home();

        assertThat(res.events()).isEmpty();
        assertThat(res.monthlyEvents()).isEmpty();
        assertThat(res.popular()).isEmpty();
    }

    private static StoreEvent event(long id, String name, LocalDateTime start, LocalDateTime end) {
        return new StoreEvent(id, 1L, name, EventType.SALE, null, null, null, null, null, start, end, true, null);
    }

    private static EventView view(StoreEvent e) {
        return new EventView(e.id(), e.id(), "ebay", e.mallId(), "eBay US", e.eventName(), e.eventType().name(),
                e.startAt().toLocalDate(), e.endAt().toLocalDate(), e.startAt(), e.endAt(), null, null, null, null,
                null, null, null, null);
    }

    /** 인기 상품: PopularProducts 의 10개를 그대로 (검색 결과와 같은 ProductSummary) */
    @Test
    void popular_topTenProducts() {
        when(rules.activeEventsOverlapping(TODAY, WINDOW_END)).thenReturn(List.of());
        when(rules.nextActiveEventStartingFrom(TODAY)).thenReturn(Optional.empty());
        var item = new com.teamsoda.globalprice.catalog.Views.ProductSummary(7, "RTX 5070", null, null, null,
                "https://img/1.jpg", null, null, null, null, List.of("최저가"), 3, 900_000L, 950_000L, "eBay US",
                List.of(), List.of());
        when(popular.top(10)).thenReturn(List.of(item));

        assertThat(controller.home().popular()).containsExactly(item);
    }
}
