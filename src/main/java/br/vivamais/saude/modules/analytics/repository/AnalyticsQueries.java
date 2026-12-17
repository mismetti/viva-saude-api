package br.vivamais.saude.modules.analytics.repository;

import br.vivamais.saude.modules.analytics.dto.IndicatorDtos.ServiceCategory;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

/**
 * Consultas de estatística. Leem SOMENTE as views {@code analytics_encounters} e {@code analytics_referrals}
 * (V11), que já vêm sem identificadores, sem texto livre e com datas no mês. Cada linha devolvida aqui é um
 * agregado: total de registros e de pessoas distintas, nunca o identificador de alguém.
 * <p>Os nomes de view e de coluna vêm só das constantes desta classe, nunca do usuário.</p>
 */
@Repository
public class AnalyticsQueries {

    /** Fonte: uma das views de estatística. */
    public enum Source {
        ENCOUNTERS("analytics_encounters"),
        REFERRALS("analytics_referrals");

        final String view;

        Source(String view) {
            this.view = view;
        }
    }

    /** Dimensões permitidas para agrupar. */
    public enum Dimension {
        MONTH("to_char(month, 'YYYY-MM')"),
        MUNICIPALITY("municipality"),
        SPECIALTY("specialty"),
        CATEGORY("service_category"),
        ENCOUNTER_TYPE("encounter_type"),
        STATUS("status"),
        PRIORITY("priority"),
        AGE_BAND("age_band");

        final String column;

        Dimension(String column) {
            this.column = column;
        }
    }

    /** Recorte aplicado a toda consulta. */
    public record Scope(LocalDate fromMonth, LocalDate toMonth, String municipality, ServiceCategory category) {
    }

    /** Um grupo: rótulo, número de registros e de pessoas distintas. */
    public record Group(String label, long records, long people) {
    }

    private final NamedParameterJdbcTemplate jdbc;

    public AnalyticsQueries(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Group total(Source source, Scope scope) {
        return total(source, scope, null, null);
    }

    /** Total com filtro extra opcional numa dimensão (ex.: STATUS em CONCLUIDO). */
    public Group total(Source source, Scope scope, Dimension dim, Collection<String> values) {
        return total(source, scope, dim, values, false);
    }

    /** Total dos grupos que NÃO estão em {@code values} (ex.: "Outras" especialidades). */
    public Group totalExcluding(Source source, Scope scope, Dimension dim, Collection<String> values) {
        return total(source, scope, dim, values, true);
    }

    private Group total(Source source, Scope scope, Dimension dim, Collection<String> values, boolean exclude) {
        MapSqlParameterSource p = new MapSqlParameterSource();
        String where = where(scope, p);
        if (dim != null && !values.isEmpty()) {
            where += " and " + dim.column + (exclude ? " not in (:values)" : " in (:values)");
            p.addValue("values", values);
        }
        return jdbc.queryForObject("select count(*) as records, count(distinct subject_id) as people from "
                        + source.view + where, p,
                (rs, i) -> new Group("TOTAL", rs.getLong("records"), rs.getLong("people")));
    }

    public List<Group> groupBy(Source source, Dimension dim, Scope scope) {
        MapSqlParameterSource p = new MapSqlParameterSource();
        String sql = "select " + dim.column + " as label, count(*) as records, count(distinct subject_id) as people from "
                + source.view + where(scope, p) + " group by 1 order by records desc, label";
        return jdbc.query(sql, p, (rs, i) -> new Group(rs.getString("label"), rs.getLong("records"), rs.getLong("people")));
    }

    /** Municípios das unidades de saúde (dado público), para o filtro. */
    public List<String> municipalities() {
        return jdbc.queryForList("select distinct municipality from health_units order by municipality",
                new MapSqlParameterSource(), String.class);
    }

    private static String where(Scope scope, MapSqlParameterSource p) {
        StringBuilder w = new StringBuilder(" where month between :fromMonth and :toMonth");
        p.addValue("fromMonth", scope.fromMonth());
        p.addValue("toMonth", scope.toMonth());
        if (scope.municipality() != null) {
            w.append(" and municipality = :municipality");
            p.addValue("municipality", scope.municipality());
        }
        if (scope.category() != null) {
            w.append(" and service_category = :category");
            p.addValue("category", scope.category().name());
        }
        return w.toString();
    }
}
