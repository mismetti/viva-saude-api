package br.vivamais.saude.integration;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Estatísticas de saúde: quem acessa, o que sai e a supressão de grupos pequenos (LGPD art. 12). */
class HealthIndicatorsIntegrationTest extends IntegrationTestSupport {

    static final int K = 10;

    @Test
    void accessByProfile() throws Exception {
        assertThat(get("/api/v1/indicators/health", login(MARINA, DEMO_PASSWORD).accessToken()).status()).isEqualTo(403);
        assertThat(get("/api/v1/indicators/health", null).status()).isEqualTo(401);
        for (String email : new String[]{ANA, ROBERTO, CAMILA}) {
            Res r = get("/api/v1/indicators/health", login(email, DEMO_PASSWORD).accessToken());
            assertThat(r.status()).as(email + ": " + r.raw()).isEqualTo(200);
        }
        // O profissional vê estatísticas de saúde, mas não os indicadores de contas.
        assertThat(get("/api/v1/indicators/users", login(ANA, DEMO_PASSWORD).accessToken()).status()).isEqualTo(403);

        String gestor = login(ROBERTO, DEMO_PASSWORD).accessToken();
        assertThat(get("/api/v1/indicators/health?months=0", gestor).status()).isEqualTo(400);
        assertThat(get("/api/v1/indicators/health?months=25", gestor).status()).isEqualTo(400);
        assertThat(get("/api/v1/indicators/health?category=XYZ", gestor).status()).isEqualTo(400);
    }

    @Test
    void onlyAggregatesLeaveTheApi() throws Exception {
        String gestor = login(ROBERTO, DEMO_PASSWORD).accessToken();
        Res r = get("/api/v1/indicators/health?months=12", gestor);
        assertThat(r.status()).as(r.raw()).isEqualTo(200);

        assertThat(r.data().path("monthly").size()).isEqualTo(12);
        assertThat(r.data().path("minGroupSize").asInt()).isEqualTo(K);

        // Nenhum identificador: nada de nome, e-mail, id de paciente, nome de profissional ou texto livre.
        assertThat(r.raw()).doesNotContain("Marina", "Ana Ribeiro", "@", MARINA_ID, "subject",
                "Consulta de rotina");
        assertThat(r.raw()).doesNotContainPattern("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");

        // Cada consulta fica na auditoria, sem titular.
        Integer audited = jdbc.queryForObject("""
                select count(*) from audit_events
                where action = 'READ_HEALTH_INDICATORS' and actor_user_id = '33333333-3333-3333-3333-333333333333'
                  and subject_user_id is null""", Integer.class);
        assertThat(audited).isPositive();
    }

    @Test
    void groupsWithFewPeopleAreHiddenEvenWithManyRecords() throws Exception {
        // Um paciente com 15 atendimentos oficiais sem unidade (município "Não informado"),
        // mais um registrado pelo próprio paciente e um excluído, que não podem contar.
        String patientId = login(registerPatient(), "Senha@2026").user().path("id").asString();
        LocalDate thisMonth = YearMonth.now(ZoneOffset.UTC).atDay(1);
        for (int i = 0; i < 15; i++) {
            insertEncounter(patientId, thisMonth, "PROFISSIONAL_SAUDE", false);
        }
        insertEncounter(patientId, thisMonth, "PACIENTE", false);
        insertEncounter(patientId, thisMonth, "PROFISSIONAL_SAUDE", true);

        Integer inView = jdbc.queryForObject("select count(*) from analytics_encounters where subject_id = ?::uuid",
                Integer.class, patientId);
        assertThat(inView).as("só os registros oficiais e não excluídos entram").isEqualTo(15);

        String gestor = login(ROBERTO, DEMO_PASSWORD).accessToken();
        for (String query : new String[]{"months=12", "months=3", "months=12&category=SAUDE_MENTAL",
                "months=1&municipality=N%C3%A3o%20informado", "months=6&municipality=Olinda"}) {
            Res r = get("/api/v1/indicators/health?" + query, gestor);
            assertThat(r.status()).as(r.raw()).isEqualTo(200);
            JsonNode d = r.data();
            int months = d.path("period").path("months").asInt();
            String municipality = text(d.path("filters").path("municipality"));
            String category = text(d.path("filters").path("category"));
            String scope = scope(months, municipality, category);

            assertDistribution(d.path("encountersByMunicipality"), "analytics_encounters", "municipality", scope, query);
            assertDistribution(d.path("encountersByCategory"), "analytics_encounters", "service_category", scope, query);
            assertDistribution(d.path("encountersByType"), "analytics_encounters", "encounter_type", scope, query);
            assertDistribution(d.path("referralsByStatus"), "analytics_referrals", "status", scope, query);
            assertDistribution(d.path("patientsByAgeBand"), "analytics_encounters", "age_band", scope, query);

            JsonNode total = d.path("summary").path("encounters");
            long people = people("analytics_encounters", scope, null, null);
            assertThat(total.path("suppressed").asBoolean()).as(query).isEqualTo(people > 0 && people < K);
        }

        // Só o "Não informado" deste mês: 15 registros, mas poucas pessoas → oculto.
        Res one = get("/api/v1/indicators/health?months=1&municipality=N%C3%A3o%20informado", gestor);
        long people = people("analytics_encounters", scope(1, "Não informado", null), null, null);
        if (people < K) {
            assertThat(one.data().path("summary").path("encounters").path("suppressed").asBoolean()).isTrue();
            assertThat(one.data().path("summary").path("encounters").has("count")).isFalse();
        }
    }

    /** Confere cada grupo contra a view: visível só com k ou mais pessoas, e nunca um único grupo oculto. */
    private void assertDistribution(JsonNode items, String view, String column, String scope, String query) {
        int hidden = 0;
        int visibleNonZero = 0;
        for (JsonNode item : items) {
            long people = people(view, scope, column, item.path("group").asString());
            boolean suppressed = item.path("suppressed").asBoolean();
            if (suppressed) {
                hidden++;
                assertThat(item.path("count").isMissingNode() || item.path("count").isNull()).isTrue();
            } else {
                if (item.path("count").asLong() > 0) {
                    visibleNonZero++;
                }
                assertThat(people).as("%s %s=%s", query, column, item.path("group").asString())
                        .satisfiesAnyOf(p -> assertThat(p).isZero(), p -> assertThat(p).isGreaterThanOrEqualTo(K));
            }
            if (people > 0 && people < K) {
                assertThat(suppressed).as("%s %s=%s tem %d pessoas", query, column, item.path("group").asString(), people)
                        .isTrue();
            }
        }
        if (visibleNonZero > 0) {
            assertThat(hidden).as("%s %s: um único grupo oculto seria descoberto por subtração", query, column)
                    .isNotEqualTo(1);
        }
    }

    private long people(String view, String scope, String column, String value) {
        // view e coluna vêm só das constantes deste teste
        String sql = "select count(distinct subject_id) from " + view + " where " + scope
                + (column == null ? "" : " and " + column + " = ?");
        Long n = column == null ? jdbc.queryForObject(sql, Long.class) : jdbc.queryForObject(sql, Long.class, value);
        return n == null ? 0 : n;
    }

    /** Campo nulo some do JSON (non_null). */
    private static String text(JsonNode node) {
        return node.isMissingNode() || node.isNull() ? null : node.asString();
    }

    private static String scope(int months, String municipality, String category) {
        YearMonth now = YearMonth.now(ZoneOffset.UTC);
        String s = "month between date '" + now.minusMonths(months - 1L).atDay(1) + "' and date '" + now.atDay(1) + "'";
        if (municipality != null) {
            s += " and municipality = '" + municipality.replace("'", "''") + "'";
        }
        if (category != null) {
            s += " and service_category = '" + category + "'";
        }
        return s;
    }

    private void insertEncounter(String patientId, LocalDate date, String source, boolean deleted) {
        UUID id = UUID.randomUUID();
        boolean byPatient = "PACIENTE".equals(source);
        jdbc.update("""
                insert into health_records (id, patient_id, category, title, event_date, event_date_precision, recorded_by,
                                            source, information_source, verification_status, deleted_at, deleted_by, deletion_reason)
                values (?, ?::uuid, 'ATENDIMENTO', 'Teste', ?, 'DIA', ?::uuid, ?, 'Teste', 'NAO_VERIFICADO',
                        case when ? then now() end, case when ? then ?::uuid end, case when ? then 'teste' end)""",
                id, patientId, date, byPatient ? patientId : ANA_ID, source, deleted, deleted, ANA_ID, deleted);
        jdbc.update("insert into health_encounters (id, encounter_type, specialty) values (?, 'CONSULTA', 'Clínica geral')", id);
    }
}
