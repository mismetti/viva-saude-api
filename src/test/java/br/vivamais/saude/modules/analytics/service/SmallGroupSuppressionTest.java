package br.vivamais.saude.modules.analytics.service;

import br.vivamais.saude.modules.analytics.dto.IndicatorDtos.CountItem;
import br.vivamais.saude.modules.analytics.repository.AnalyticsQueries.Group;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class SmallGroupSuppressionTest {

    private final SmallGroupSuppression s = new SmallGroupSuppression(10);

    @Test
    void decidesByPeopleNotByRecords() {
        // 40 consultas de 3 pessoas: oculto. 12 consultas de 12 pessoas: visível.
        assertThat(s.single("X", new Group("X", 40, 3)).suppressed()).isTrue();
        assertThat(s.single("X", new Group("X", 40, 3)).count()).isNull();
        assertThat(s.single("Y", new Group("Y", 12, 12)).count()).isEqualTo(12);
    }

    @Test
    void zeroIsShown() {
        CountItem zero = s.single("Z", new Group("Z", 0, 0));
        assertThat(zero.suppressed()).isFalse();
        assertThat(zero.count()).isZero();
    }

    @Test
    void aSingleHiddenGroupHidesTheNextSmallestToo() {
        List<CountItem> out = s.records(List.of(
                new Group("A", 200, 80), new Group("B", 60, 25), new Group("C", 30, 12), new Group("D", 9, 4)));
        assertThat(out).extracting(CountItem::suppressed).containsExactly(false, false, true, true);
        assertThat(out.get(2).count()).isNull();
    }

    @Test
    void twoHiddenGroupsNeedNoComplement() {
        List<CountItem> out = s.records(List.of(
                new Group("A", 200, 80), new Group("B", 60, 25), new Group("C", 8, 2), new Group("D", 9, 4)));
        assertThat(out).extracting(CountItem::suppressed).containsExactly(false, false, true, true);
    }

    @Test
    void peopleDistributionShowsPeople() {
        List<CountItem> out = s.people(List.of(new Group("18-29", 90, 30), new Group("30-39", 50, 20)));
        assertThat(out).extracting(CountItem::count).containsExactly(30L, 20L);
    }
}
