package br.vivamais.saude.modules.analytics.service;

import br.vivamais.saude.modules.analytics.dto.IndicatorDtos.CountItem;
import br.vivamais.saude.modules.analytics.dto.IndicatorDtos.Filters;
import br.vivamais.saude.modules.analytics.dto.IndicatorDtos.HealthIndicatorsResponse;
import br.vivamais.saude.modules.analytics.dto.IndicatorDtos.MonthlyPoint;
import br.vivamais.saude.modules.analytics.dto.IndicatorDtos.Period;
import br.vivamais.saude.modules.analytics.dto.IndicatorDtos.ServiceCategory;
import br.vivamais.saude.modules.analytics.dto.IndicatorDtos.Summary;
import br.vivamais.saude.modules.analytics.repository.AnalyticsQueries;
import br.vivamais.saude.modules.analytics.repository.AnalyticsQueries.Dimension;
import br.vivamais.saude.modules.analytics.repository.AnalyticsQueries.Group;
import br.vivamais.saude.modules.analytics.repository.AnalyticsQueries.Scope;
import br.vivamais.saude.modules.analytics.repository.AnalyticsQueries.Source;
import br.vivamais.saude.modules.privacy.entity.AuditAction;
import br.vivamais.saude.modules.privacy.entity.AuditOutcome;
import br.vivamais.saude.modules.privacy.service.AuditService;
import br.vivamais.saude.modules.privacy.service.AuditService.AuditEntry;
import br.vivamais.saude.shared.config.AppProperties;
import br.vivamais.saude.shared.security.CurrentUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Estatísticas de saúde a partir do prontuário, só anonimizadas e agregadas (LGPD art. 12).
 * <ul>
 *   <li>Fonte: as views de V11, sem identificadores, texto livre nem data exata.</li>
 *   <li>Saída: só contagens; grupos com menos de {@code app.privacy.min-group-size} pessoas ficam ocultos
 *   ({@link SmallGroupSuppression}).</li>
 *   <li>Cada consulta fica na auditoria, com o recorte usado (sem titular: não há dado pessoal).</li>
 * </ul>
 */
@Service
public class HealthIndicatorService {

    static final int TOP_SPECIALTIES = 6;
    static final String OTHER = "Outras";

    private final AnalyticsQueries queries;
    private final AuditService audit;
    private final Clock clock;
    private final int minGroupSize;
    private final SmallGroupSuppression suppression;

    public HealthIndicatorService(AnalyticsQueries queries, AuditService audit, Clock clock, AppProperties props) {
        this.queries = queries;
        this.audit = audit;
        this.clock = clock;
        this.minGroupSize = props.privacy().minGroupSize();
        this.suppression = new SmallGroupSuppression(minGroupSize);
    }

    @Transactional(readOnly = true)
    public HealthIndicatorsResponse health(CurrentUser user, int months, String municipality, ServiceCategory category) {
        String place = municipality == null || municipality.isBlank() ? null : municipality.trim();
        YearMonth current = YearMonth.now(clock.withZone(ZoneOffset.UTC));
        YearMonth first = current.minusMonths(months - 1L);
        Scope scope = new Scope(first.atDay(1), current.atDay(1), place, category);

        Group encounters = queries.total(Source.ENCOUNTERS, scope);
        Group referrals = queries.total(Source.REFERRALS, scope);
        Group concluded = queries.total(Source.REFERRALS, scope, Dimension.STATUS, List.of("CONCLUIDO"));
        Group open = queries.total(Source.REFERRALS, scope, Dimension.STATUS, List.of("SOLICITADO", "AGENDADO"));
        CountItem referralsItem = suppression.single("REFERRALS", referrals);
        CountItem concludedItem = suppression.single("REFERRALS_CONCLUDED", concluded);
        Double rate = referralsItem.suppressed() || concludedItem.suppressed() || referrals.records() == 0 ? null
                : (double) concluded.records() / referrals.records();
        Summary summary = new Summary(suppression.single("ENCOUNTERS", encounters),
                suppression.people("PATIENTS_ATTENDED", encounters), referralsItem, concludedItem,
                suppression.single("REFERRALS_OPEN", open), rate);

        audit.record(AuditEntry.of(AuditAction.READ_HEALTH_INDICATORS, AuditOutcome.SUCCESS)
                .actor(user.id(), user.role().name())
                .resource("HEALTH_INDICATORS", null)
                .detail("months", months)
                .detail("municipality", place)
                .detail("category", category == null ? null : category.name()));

        return new HealthIndicatorsResponse(
                new Period(scope.fromMonth(), scope.toMonth(), months),
                new Filters(place, category),
                summary,
                monthly(scope, first, current),
                suppression.records(queries.groupBy(Source.ENCOUNTERS, Dimension.CATEGORY, scope)),
                suppression.records(queries.groupBy(Source.ENCOUNTERS, Dimension.ENCOUNTER_TYPE, scope)),
                suppression.records(topSpecialties(scope)),
                suppression.records(queries.groupBy(Source.ENCOUNTERS, Dimension.MUNICIPALITY, scope)),
                suppression.records(queries.groupBy(Source.REFERRALS, Dimension.STATUS, scope)),
                suppression.records(queries.groupBy(Source.REFERRALS, Dimension.PRIORITY, scope)),
                suppression.people(queries.groupBy(Source.ENCOUNTERS, Dimension.AGE_BAND, scope)),
                queries.municipalities(),
                minGroupSize,
                clock.instant());
    }

    /** Todos os meses do período, inclusive os sem registro (zero não identifica ninguém). */
    private List<MonthlyPoint> monthly(Scope scope, YearMonth first, YearMonth last) {
        List<YearMonth> months = new ArrayList<>();
        for (YearMonth m = first; !m.isAfter(last); m = m.plusMonths(1)) {
            months.add(m);
        }
        List<CountItem> enc = suppression.records(fill(months, queries.groupBy(Source.ENCOUNTERS, Dimension.MONTH, scope)));
        List<CountItem> ref = suppression.records(fill(months, queries.groupBy(Source.REFERRALS, Dimension.MONTH, scope)));
        List<MonthlyPoint> out = new ArrayList<>(months.size());
        for (int i = 0; i < months.size(); i++) {
            out.add(new MonthlyPoint(months.get(i).toString(), enc.get(i), ref.get(i)));
        }
        return out;
    }

    private static List<Group> fill(List<YearMonth> months, List<Group> found) {
        Map<String, Group> byMonth = found.stream().collect(Collectors.toMap(Group::label, Function.identity()));
        return months.stream().map(m -> byMonth.getOrDefault(m.toString(), new Group(m.toString(), 0, 0))).toList();
    }

    /** As especialidades mais frequentes; o resto vira "Outras" (contando cada pessoa uma vez só). */
    private List<Group> topSpecialties(Scope scope) {
        List<Group> all = queries.groupBy(Source.ENCOUNTERS, Dimension.SPECIALTY, scope);
        if (all.size() <= TOP_SPECIALTIES + 1) {
            return all;
        }
        List<Group> top = new ArrayList<>(all.subList(0, TOP_SPECIALTIES));
        Group rest = queries.totalExcluding(Source.ENCOUNTERS, scope, Dimension.SPECIALTY,
                top.stream().map(Group::label).toList());
        top.add(new Group(OTHER, rest.records(), rest.people()));
        return top;
    }
}
