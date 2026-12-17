package br.vivamais.saude.integration;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Sobe a aplicação inteira contra PostgreSQL + PostGIS real:
 * Flyway, validação do esquema pelo Hibernate 7, segurança JWT, PostGIS e auditoria.
 */
class ApiIntegrationTest extends IntegrationTestSupport {

    @Test
    void flywayAppliedMigrationsAndSeeds() {
        assertThat(jdbc.queryForObject("SELECT count(*) FROM flyway_schema_history WHERE success", Integer.class)).isGreaterThanOrEqualTo(9);
        assertThat(jdbc.queryForObject("SELECT postgis_lib_version()", String.class)).startsWith("3.");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM health_units", Integer.class)).isEqualTo(7);
        assertThat(jdbc.queryForObject("SELECT role FROM users WHERE id = '" + MARINA_ID + "'", String.class)).isEqualTo("PACIENTE");
    }

    @Test
    void healthAndDocsArePublic() throws Exception {
        assertThat(get("/actuator/health", null).status()).isEqualTo(200);
        Res docs = get("/v3/api-docs", null);
        assertThat(docs.status()).isEqualTo(200);
        assertThat(docs.raw()).contains("/api/v1/auth/register", "/api/v1/auth/refresh", "/api/v1/auth/logout",
                "/api/v1/auth/password/forgot", "/api/v1/users/me", "/api/v1/admin/users", "/api/v1/patients/{patientId}/summary");
    }

    @Test
    void crisisContactsArePublic() throws Exception {
        Res r = get("/api/v1/crisis/contacts", null);
        assertThat(r.body().path("success").asBoolean()).isTrue();
        assertThat(r.data().toString()).contains("\"192\"", "\"188\"");
    }

    @Test
    void protectedEndpointWithoutTokenReturns401Envelope() throws Exception {
        Res r = get("/api/v1/auth/me", null);
        assertThat(r.status()).isEqualTo(401);
        assertThat(r.errorCode()).isEqualTo("UNAUTHENTICATED");
    }

    @Test
    void loginThenMeThenAccessLog() throws Exception {
        String token = login(MARINA, DEMO_PASSWORD).accessToken();

        Res me = get("/api/v1/auth/me", token);
        assertThat(me.data().path("role").asString()).isEqualTo("PACIENTE");
        assertThat(me.data().path("permissions").toString()).contains("PATIENT_DATA_SELF");

        Res log = get("/api/v1/privacy/me/access-log", token);
        assertThat(log.data().path("items").toString()).contains("LOGIN", "Você");
    }

    @Test
    void wrongPasswordIs401AndIsAudited() throws Exception {
        Integer before = jdbc.queryForObject("SELECT count(*) FROM audit_events WHERE outcome = 'FAILURE'", Integer.class);

        Res r = post("/api/v1/auth/login", Map.of("email", JOAO, "password", "errada1"), null, null);

        assertThat(r.status()).isEqualTo(401);
        assertThat(r.errorCode()).isEqualTo("INVALID_CREDENTIALS");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM audit_events WHERE outcome = 'FAILURE'", Integer.class))
                .isEqualTo(before + 1);
        jdbc.update("UPDATE users SET failed_login_attempts = 0 WHERE email = ?", JOAO);
    }

    @Test
    void nearbyUsesPostgisAndSortsByDistance() throws Exception {
        Res r = get("/api/v1/health-units/nearby?lat=-8.0476&lng=-34.877&radiusKm=3", null);
        JsonNode first = r.data().path("items").get(0);
        assertThat(first.path("unit").path("name").asString()).isEqualTo("UBS Vila Nova");
        assertThat(first.path("distanceMeters").asLong()).isZero();
        assertThat(r.data().path("items").size()).isEqualTo(3);
    }

    @Test
    void searchFiltersByType() throws Exception {
        Res r = get("/api/v1/health-units?type=CAPS_IJ", null);
        assertThat(r.data().path("totalElements").asInt()).isEqualTo(1);
        assertThat(r.data().path("items").get(0).path("services").size()).isEqualTo(2);
    }
}
