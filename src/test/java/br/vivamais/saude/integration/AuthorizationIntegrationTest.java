package br.vivamais.saude.integration;

import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Controle de acesso por perfil e proteção dos dados de cada paciente. */
class AuthorizationIntegrationTest extends IntegrationTestSupport {

    // ---- dados de pacientes ---------------------------------------------------------------

    @Test
    void patientSeesOnlyOwnData() throws Exception {
        String token = login(MARINA, DEMO_PASSWORD).accessToken();

        assertThat(get("/api/v1/patients/me/summary", token).data().path("id").asString()).isEqualTo(MARINA_ID);
        assertThat(get("/api/v1/patients/" + MARINA_ID + "/summary", token).status()).isEqualTo(200);

        // Trocar o id na URL não dá acesso a outro paciente.
        Res other = get("/api/v1/patients/" + JOAO_ID + "/summary", token);
        assertThat(other.status()).isEqualTo(403);
        assertThat(other.errorCode()).isEqualTo("PATIENT_ACCESS_DENIED");
        assertThat(other.raw()).doesNotContain("João");

        // Paciente inexistente: mesma resposta (não revela quem existe).
        Res ghost = get("/api/v1/patients/" + UUID.randomUUID() + "/summary", token);
        assertThat(ghost.status()).isEqualTo(403);
        assertThat(ghost.errorCode()).isEqualTo("PATIENT_ACCESS_DENIED");

        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM audit_events WHERE action = 'READ_PATIENT_SUMMARY' AND outcome = 'DENIED'
                AND actor_user_id = ?::uuid AND subject_user_id = ?::uuid""", Integer.class, MARINA_ID, JOAO_ID))
                .isGreaterThanOrEqualTo(1);
    }

    @Test
    void professionalSeesOnlyAuthorizedPatients() throws Exception {
        String ana = login(ANA, DEMO_PASSWORD).accessToken();

        Res marina = get("/api/v1/patients/" + MARINA_ID + "/summary", ana);
        assertThat(marina.status()).isEqualTo(200);
        assertThat(marina.data().path("fullName").asString()).isEqualTo("Marina Alves");
        assertThat(marina.raw()).doesNotContain("52998224725", "cpf");

        assertThat(get("/api/v1/patients/" + JOAO_ID + "/summary", ana).status()).isEqualTo(403);
        assertThat(get("/api/v1/patients", ana).data().toString()).contains(MARINA_ID).doesNotContain(JOAO_ID);
        assertThat(get("/api/v1/patients/me/summary", ana).status()).isEqualTo(403);

        // Marina vê o acesso da profissional em "Quem acessou meus dados".
        String marinaToken = login(MARINA, DEMO_PASSWORD).accessToken();
        assertThat(get("/api/v1/privacy/me/access-log", marinaToken).data().toString())
                .contains("Dra. Ana Ribeiro", "READ_PATIENT_SUMMARY");
    }

    @Test
    void managerAndAdminCannotReadPatientData() throws Exception {
        for (String email : new String[]{ROBERTO, CAMILA}) {
            String token = login(email, DEMO_PASSWORD).accessToken();
            Res r = get("/api/v1/patients/" + MARINA_ID + "/summary", token);
            assertThat(r.status()).as(email).isEqualTo(403);
            assertThat(get("/api/v1/patients", token).status()).isEqualTo(403);
        }
    }

    // ---- indicadores e administração ------------------------------------------------------

    @Test
    void indicatorsOnlyForManagerAndAdmin() throws Exception {
        Res gestor = get("/api/v1/indicators/users", login(ROBERTO, DEMO_PASSWORD).accessToken());
        assertThat(gestor.status()).isEqualTo(200);
        assertThat(gestor.data().path("activeUsersByRole").size()).isEqualTo(4);
        assertThat(gestor.raw()).doesNotContain("@exemplo", "Marina");

        assertThat(get("/api/v1/indicators/users", login(CAMILA, DEMO_PASSWORD).accessToken()).status()).isEqualTo(200);
        assertThat(get("/api/v1/indicators/users", login(MARINA, DEMO_PASSWORD).accessToken()).status()).isEqualTo(403);
        assertThat(get("/api/v1/indicators/users", login(ANA, DEMO_PASSWORD).accessToken()).status()).isEqualTo(403);
    }

    @Test
    void adminEndpointsOnlyForAdmin() throws Exception {
        for (String email : new String[]{MARINA, ANA, ROBERTO}) {
            String token = login(email, DEMO_PASSWORD).accessToken();
            Res r = get("/api/v1/admin/users", token);
            assertThat(r.status()).as(email).isEqualTo(403);
            assertThat(r.errorCode()).isEqualTo("ACCESS_DENIED");
            assertThat(get("/api/v1/admin/settings", token).status()).isEqualTo(403);
        }

        String admin = login(CAMILA, DEMO_PASSWORD).accessToken();
        Res list = get("/api/v1/admin/users?role=PACIENTE&search=marina", admin);
        assertThat(list.status()).as(list.raw()).isEqualTo(200);
        assertThat(list.data().path("items").get(0).path("cpf").asString()).isEqualTo("***.982.247-**");
        assertThat(list.raw()).doesNotContain("password", "$2a$", "52998224725");

        Res settings = get("/api/v1/admin/settings", admin);
        assertThat(settings.data().path("accessTokenTtlSeconds").asLong()).isEqualTo(900);
        assertThat(settings.raw()).doesNotContain("secret", "dev-only");
    }

    @Test
    void adminCreatesProfessionalWhoNeedsAGrantToSeeAPatient() throws Exception {
        String admin = login(CAMILA, DEMO_PASSWORD).accessToken();
        String email = randomEmail();

        Res created = post("/api/v1/admin/users", Map.of("fullName", "Dr. Paulo Lima", "email", email,
                "cpf", randomCpf(), "role", "PROFISSIONAL_SAUDE"), admin, null);
        assertThat(created.status()).as(created.raw()).isEqualTo(201);
        String paulo = created.data().path("id").asString();

        // Convite (simulado) → define a senha.
        String code = get("/api/v1/dev/mailbox?email=" + email, null).data().get(0).path("token").asString();
        assertThat(post("/api/v1/auth/password/reset", Map.of("token", code, "newPassword", "Paulo@2026"), null, null).status())
                .isEqualTo(200);
        String pauloToken = login(email, "Paulo@2026").accessToken();

        assertThat(get("/api/v1/patients/" + JOAO_ID + "/summary", pauloToken).status()).isEqualTo(403);

        // Quem concede o acesso é a gestão; a administração só cria a conta.
        Res grant = post("/api/v1/care-access", Map.of("patientId", JOAO_ID, "professionalId", paulo,
                "reason", "Consulta na UBS"), login(ROBERTO, DEMO_PASSWORD).accessToken(), null);
        assertThat(grant.status()).as(grant.raw()).isEqualTo(201);
        assertThat(get("/api/v1/patients/" + JOAO_ID + "/summary", pauloToken).status()).isEqualTo(200);

        // O paciente vê quem tem acesso e revoga.
        String joao = login(JOAO, DEMO_PASSWORD).accessToken();
        Res mine = get("/api/v1/care-access/me", joao);
        assertThat(mine.data().toString()).contains("Dr. Paulo Lima");
        String grantId = grant.data().path("id").asString();

        // Outro paciente não consegue revogar (nem descobrir) a autorização de João.
        assertThat(delete("/api/v1/care-access/" + grantId, login(MARINA, DEMO_PASSWORD).accessToken()).status()).isEqualTo(404);

        assertThat(delete("/api/v1/care-access/" + grantId, joao).status()).isEqualTo(200);
        assertThat(get("/api/v1/patients/" + JOAO_ID + "/summary", pauloToken).status()).isEqualTo(403);

        // Profissional não concede acesso a si mesmo.
        assertThat(post("/api/v1/care-access", Map.of("patientId", JOAO_ID, "professionalId", paulo,
                "reason", "auto"), pauloToken, null).status()).isEqualTo(403);
    }

    @Test
    void deactivationAndRoleChangeTakeEffectImmediately() throws Exception {
        String admin = login(CAMILA, DEMO_PASSWORD).accessToken();
        String email = registerPatient();
        Session patient = login(email, "Senha@2026");
        String id = patient.user().path("id").asString();

        Res promoted = patch("/api/v1/admin/users/" + id + "/role", Map.of("role", "GESTOR"), admin);
        assertThat(promoted.status()).isEqualTo(200);
        assertThat(get("/api/v1/auth/me", patient.accessToken()).status()).as("token com perfil antigo").isEqualTo(401);
        Session asGestor = login(email, "Senha@2026");
        assertThat(asGestor.user().path("role").asString()).isEqualTo("GESTOR");

        assertThat(patch("/api/v1/admin/users/" + id + "/status", Map.of("active", false), admin).status()).isEqualTo(200);
        assertThat(get("/api/v1/auth/me", asGestor.accessToken()).status()).isEqualTo(401);
        assertThat(post("/api/v1/auth/login", Map.of("email", email, "password", "Senha@2026"), null, null).status())
                .isEqualTo(401);
    }

    @Test
    void adminCannotLockThemselvesOut() throws Exception {
        String admin = login(CAMILA, DEMO_PASSWORD).accessToken();
        String self = "55555555-5555-5555-5555-555555555555";
        Res r = patch("/api/v1/admin/users/" + self + "/status", Map.of("active", false), admin);
        assertThat(r.status()).isEqualTo(422);
        assertThat(r.errorCode()).isEqualTo("SELF_CHANGE_NOT_ALLOWED");
        assertThat(patch("/api/v1/admin/users/" + self + "/role", Map.of("role", "PACIENTE"), admin).status()).isEqualTo(422);
    }

    @Test
    void everyAuthenticatedProfileCanManageOwnProfile() throws Exception {
        for (String email : new String[]{MARINA, ANA, ROBERTO, CAMILA}) {
            Res r = get("/api/v1/users/me", login(email, DEMO_PASSWORD).accessToken());
            assertThat(r.status()).as(email).isEqualTo(200);
            assertThat(r.data().path("email").asString()).isEqualTo(email);
        }
    }
}
