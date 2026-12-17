package br.vivamais.saude.integration;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Gestão: lista de pacientes ativos com quem os atende e transferência entre profissionais. */
class CareTeamIntegrationTest extends IntegrationTestSupport {

    static final String CARLOS = "carlos.mendes@exemplo.gov.br";
    static final String CARLOS_ID = "77777777-7777-7777-7777-777777777777";

    @Test
    void onlyManagerAndAdminSeeTheCareTeam() throws Exception {
        for (String email : new String[]{MARINA, ANA}) {
            String token = login(email, DEMO_PASSWORD).accessToken();
            assertThat(get("/api/v1/care-access/patients", token).status()).as(email).isEqualTo(403);
            assertThat(get("/api/v1/care-access/professionals", token).status()).as(email).isEqualTo(403);
            assertThat(post("/api/v1/care-access/transfers", transfer(MARINA_ID, ANA_ID, CARLOS_ID), token, null)
                    .status()).as(email).isEqualTo(403);
        }
        assertThat(get("/api/v1/care-access/patients", login(CAMILA, DEMO_PASSWORD).accessToken()).status())
                .isEqualTo(200);

        Res list = get("/api/v1/care-access/patients?search=marina", login(ROBERTO, DEMO_PASSWORD).accessToken());
        assertThat(list.status()).as(list.raw()).isEqualTo(200);
        JsonNode marina = list.data().path("items").get(0);
        assertThat(marina.path("fullName").asString()).isEqualTo("Marina Alves");
        assertThat(marina.path("professionals").toString()).contains("Dra. Ana Ribeiro");
        // Identificação mínima: nada de CPF, e-mail, telefone ou nascimento.
        assertThat(list.raw()).doesNotContain("52998224725", "@exemplo", "81988887777", "1991-03-14", "cpf");
    }

    @Test
    void managerAssignsAndTransfersAPatient() throws Exception {
        String gestor = login(ROBERTO, DEMO_PASSWORD).accessToken();
        String email = registerPatient();
        Session patient = login(email, "Senha@2026");
        String patientId = patient.user().path("id").asString();
        String ana = login(ANA, DEMO_PASSWORD).accessToken();
        String carlos = login(CARLOS, DEMO_PASSWORD).accessToken();

        Res found = get("/api/v1/care-access/patients?search=" + email, gestor);
        assertThat(found.data().path("totalElements").asLong()).isEqualTo(1);
        assertThat(found.data().path("items").get(0).path("professionals").size()).isZero();

        // Sem profissional de origem: só atribui.
        Res assigned = post("/api/v1/care-access/transfers", transfer(patientId, null, ANA_ID), gestor, null);
        assertThat(assigned.status()).as(assigned.raw()).isEqualTo(200);
        assertThat(assigned.data().path("revoked").isMissingNode() || assigned.data().path("revoked").isNull()).isTrue();
        assertThat(get("/api/v1/patients/" + patientId + "/summary", ana).status()).isEqualTo(200);

        // Ana → Carlos: Ana perde o acesso, Carlos ganha.
        Res moved = post("/api/v1/care-access/transfers", transfer(patientId, ANA_ID, CARLOS_ID), gestor, null);
        assertThat(moved.status()).as(moved.raw()).isEqualTo(200);
        assertThat(moved.data().path("revoked").path("active").asBoolean()).isFalse();
        assertThat(moved.data().path("granted").path("professionalName").asString()).isEqualTo("Dr. Carlos Mendes");
        assertThat(get("/api/v1/patients/" + patientId + "/summary", ana).status()).isEqualTo(403);
        assertThat(get("/api/v1/patients/" + patientId + "/summary", carlos).status()).isEqualTo(200);

        JsonNode now = get("/api/v1/care-access/patients?search=" + email, gestor).data().path("items").get(0);
        assertThat(now.path("professionals").size()).isEqualTo(1);
        assertThat(now.path("professionals").get(0).path("professionalId").asString()).isEqualTo(CARLOS_ID);

        Res pros = get("/api/v1/care-access/professionals", gestor);
        assertThat(pros.raw()).contains("Dr. Carlos Mendes", "Dra. Ana Ribeiro").doesNotContain("@exemplo");

        // Ana não atende mais; Carlos já atende; origem e destino iguais.
        Res stale = post("/api/v1/care-access/transfers", transfer(patientId, ANA_ID, CARLOS_ID), gestor, null);
        assertThat(stale.errorCode()).as(stale.raw()).isEqualTo("NOT_ASSIGNED");
        Res dup = post("/api/v1/care-access/transfers", transfer(patientId, null, CARLOS_ID), gestor, null);
        assertThat(dup.status()).isEqualTo(409);
        assertThat(dup.errorCode()).isEqualTo("CARE_ACCESS_EXISTS");
        Res same = post("/api/v1/care-access/transfers", transfer(patientId, CARLOS_ID, CARLOS_ID), gestor, null);
        assertThat(same.errorCode()).isEqualTo("SAME_PROFESSIONAL");
        // Destino precisa ser profissional de saúde.
        Res notPro = post("/api/v1/care-access/transfers", transfer(patientId, CARLOS_ID, MARINA_ID), gestor, null);
        assertThat(notPro.errorCode()).isEqualTo("PROFESSIONAL_REQUIRED");
        assertThat(get("/api/v1/patients/" + patientId + "/summary", carlos).status()).isEqualTo(200);

        // O paciente vê o histórico das autorizações, e tudo ficou na auditoria.
        assertThat(get("/api/v1/care-access/me", patient.accessToken()).data().toString())
                .contains("Dra. Ana Ribeiro", "Dr. Carlos Mendes");
        Integer events = jdbc.queryForObject("""
                select count(*) from audit_events where subject_user_id = ?::uuid
                  and action in ('CARE_ACCESS_GRANTED', 'CARE_ACCESS_REVOKED')""", Integer.class, patientId);
        assertThat(events).isEqualTo(3);
    }

    private static Map<String, Object> transfer(String patientId, String from, String to) {
        Map<String, Object> body = new HashMap<>();
        body.put("patientId", patientId);
        if (from != null) {
            body.put("fromProfessionalId", from);
        }
        body.put("toProfessionalId", to);
        body.put("reason", "Remanejamento de equipe");
        return body;
    }
}
