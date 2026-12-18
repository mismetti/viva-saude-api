package br.vivamais.saude.integration;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Cadastro, login, renovação, logout, recuperação e troca de senha, de ponta a ponta. */
@ExtendWith(OutputCaptureExtension.class)
class AuthFlowIntegrationTest extends IntegrationTestSupport {

    @Autowired JwtEncoder encoder;

    @Test
    void registerAlwaysCreatesPatientAndNeverReturnsSecrets() throws Exception {
        String email = randomEmail();
        String cpf = randomCpf();
        Map<String, Object> body = new HashMap<>(Map.of(
                "fullName", "Lucas Martins", "email", email.toUpperCase(), "cpf", cpf,
                "password", "Senha@2026", "phone", "(81) 98888-7777", "birthDate", "1990-05-20",
                "acceptTerms", true));
        body.put("role", "ADMIN"); // tentativa de escalar privilégio pelo cadastro

        Res r = post("/api/v1/auth/register", body, null, null);

        assertThat(r.status()).isEqualTo(201);
        assertThat(r.data().path("role").asString()).isEqualTo("PACIENTE");
        assertThat(r.data().path("email").asString()).isEqualTo(email);
        assertThat(r.raw()).doesNotContain("Senha@2026", "password", "$2a$", cpf);

        Map<String, Object> row = jdbc.queryForMap("SELECT password_hash, cpf, phone, role FROM users WHERE email = ?", email);
        assertThat((String) row.get("password_hash")).startsWith("$2a$").doesNotContain("Senha@2026");
        assertThat(row.get("cpf")).isEqualTo(cpf);
        assertThat(row.get("phone")).isEqualTo("81988887777");
        assertThat(row.get("role")).isEqualTo("PACIENTE");
    }

    @Test
    void registerRejectsDuplicatesWithoutSayingWhich() throws Exception {
        String email = registerPatient();
        Res sameEmail = post("/api/v1/auth/register", Map.of("fullName", "Outra Pessoa", "email", email,
                "cpf", randomCpf(), "password", "Senha@2026", "acceptTerms", true), null, null);
        Res sameCpf = post("/api/v1/auth/register", Map.of("fullName", "Outra Pessoa", "email", randomEmail(),
                "cpf", "529.982.247-25", "password", "Senha@2026", "acceptTerms", true), null, null);

        assertThat(sameEmail.status()).isEqualTo(409);
        assertThat(sameCpf.status()).isEqualTo(409);
        assertThat(sameEmail.errorCode()).isEqualTo("REGISTRATION_CONFLICT");
        assertThat(sameEmail.body().path("error").path("message").asString())
                .isEqualTo(sameCpf.body().path("error").path("message").asString());
    }

    @Test
    void registerValidatesFields() throws Exception {
        Res r = post("/api/v1/auth/register", Map.of("fullName", "Lu", "email", "lu@semponto",
                "cpf", "111.111.111-11", "password", "12345678", "acceptTerms", false), null, null);

        assertThat(r.status()).isEqualTo(400);
        assertThat(r.errorCode()).isEqualTo("VALIDATION_ERROR");
        assertThat(r.body().path("error").path("fields").toString())
                .contains("\"fullName\"", "\"email\"", "\"cpf\"", "\"password\"", "\"acceptTerms\"")
                .doesNotContain("12345678");
    }

    @Test
    void loginSetsSecureRefreshCookieAndProfileMasksCpf() throws Exception {
        Res r = post("/api/v1/auth/login", Map.of("email", MARINA, "password", DEMO_PASSWORD), null, null);

        assertThat(r.status()).isEqualTo(200);
        assertThat(r.data().path("expiresIn").asLong()).isEqualTo(900);
        assertThat(r.refreshCookie()).isNotBlank();
        assertThat(r.raw()).doesNotContain(r.refreshCookie()).doesNotContain("refreshToken");
        assertThat(r.setCookies().getFirst()).contains("HttpOnly", "SameSite=Strict", "Path=/api/v1/auth");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM refresh_tokens WHERE token_hash = ?", Integer.class,
                r.refreshCookie())).as("token em claro nunca é guardado").isZero();

        Res profile = get("/api/v1/users/me", r.data().path("accessToken").asString());
        assertThat(profile.data().path("cpf").asString()).isEqualTo("***.982.247-**");
        assertThat(profile.raw()).doesNotContain("52998224725", "password");
    }

    @Test
    void updateProfileChangesOnlyAllowedFields() throws Exception {
        String email = registerPatient();
        Session s = login(email, "Senha@2026");

        Res r = put("/api/v1/users/me", Map.of("fullName", "Nome Atualizado", "phone", "(81) 3333-4444",
                "birthDate", "1988-01-10", "email", "hacker@exemplo.com", "role", "ADMIN"), s.accessToken());

        assertThat(r.status()).as(r.raw()).isEqualTo(200);
        assertThat(r.data().path("fullName").asString()).isEqualTo("Nome Atualizado");
        assertThat(r.data().path("phone").asString()).isEqualTo("8133334444");
        assertThat(r.data().path("email").asString()).isEqualTo(email);
        assertThat(r.data().path("role").asString()).isEqualTo("PACIENTE");

        Res invalid = put("/api/v1/users/me", Map.of("fullName", "", "phone", "abc"), s.accessToken());
        assertThat(invalid.status()).isEqualTo(400);
    }

    @Test
    void refreshRotatesAndReuseRevokesTheSession() throws Exception {
        Session s = login(registerPatient(), "Senha@2026");

        Res first = post("/api/v1/auth/refresh", null, null, s.refreshToken());
        assertThat(first.status()).as(first.raw()).isEqualTo(200);
        assertThat(first.refreshCookie()).isNotEqualTo(s.refreshToken());
        String newAccess = first.data().path("accessToken").asString();
        assertThat(get("/api/v1/auth/me", newAccess).status()).isEqualTo(200);

        // Token antigo reapresentado (ex.: roubado): sessão inteira revogada.
        Res reuse = post("/api/v1/auth/refresh", null, null, s.refreshToken());
        assertThat(reuse.status()).isEqualTo(401);
        assertThat(reuse.errorCode()).isEqualTo("INVALID_REFRESH_TOKEN");
        assertThat(get("/api/v1/auth/me", newAccess).status()).isEqualTo(401);
        assertThat(post("/api/v1/auth/refresh", null, null, first.refreshCookie()).status()).isEqualTo(401);
    }

    @Test
    void refreshCookieOnlyWorksFromAllowedOrigins() throws Exception {
        Session s = login(registerPatient(), "Senha@2026");

        // Com SameSite=None (front em outro domínio) o navegador mandaria o cookie a partir de qualquer site:
        // quem barra é o CORS, antes de o token ser usado (a sessão continua válida).
        assertThat(postFromOrigin("/api/v1/auth/refresh", "https://site-malicioso.example", s.refreshToken()))
                .isEqualTo(403);
        assertThat(postFromOrigin("/api/v1/auth/logout", "https://site-malicioso.example", s.refreshToken()))
                .isEqualTo(403);
        assertThat(postFromOrigin("/api/v1/auth/refresh", "http://localhost:5173", s.refreshToken()))
                .isEqualTo(200);
    }

    @Test
    void refreshIgnoresExpiredBearerHeaderAndRejectsMissingCookie() throws Exception {
        Session s = login(registerPatient(), "Senha@2026");
        Res withJunkBearer = post("/api/v1/auth/refresh", null, "token.invalido.qualquer", s.refreshToken());
        assertThat(withJunkBearer.status()).isEqualTo(200);

        Res noCookie = post("/api/v1/auth/refresh", null, null, null);
        assertThat(noCookie.status()).isEqualTo(401);
    }

    @Test
    void logoutInvalidatesAccessAndRefreshImmediately() throws Exception {
        Session s = login(registerPatient(), "Senha@2026");
        assertThat(get("/api/v1/auth/me", s.accessToken()).status()).isEqualTo(200);

        Res out = post("/api/v1/auth/logout", null, s.accessToken(), s.refreshToken());

        assertThat(out.status()).isEqualTo(200);
        assertThat(out.setCookies().getFirst()).contains("Max-Age=0");
        assertThat(get("/api/v1/auth/me", s.accessToken()).status()).isEqualTo(401);
        assertThat(post("/api/v1/auth/refresh", null, null, s.refreshToken()).status()).isEqualTo(401);
    }

    @Test
    void logoutWithOnlyTheCookieAlsoWorks() throws Exception {
        Session s = login(registerPatient(), "Senha@2026");
        assertThat(post("/api/v1/auth/logout", null, null, s.refreshToken()).status()).isEqualTo(200);
        assertThat(get("/api/v1/auth/me", s.accessToken()).status()).isEqualTo(401);
    }

    @Test
    void logoutAllEndsEverySession() throws Exception {
        String email = registerPatient();
        Session phone = login(email, "Senha@2026");
        Session laptop = login(email, "Senha@2026");

        assertThat(post("/api/v1/auth/logout-all", null, laptop.accessToken(), null).status()).isEqualTo(200);

        assertThat(get("/api/v1/auth/me", phone.accessToken()).status()).isEqualTo(401);
        assertThat(get("/api/v1/auth/me", laptop.accessToken()).status()).isEqualTo(401);
    }

    @Test
    void forgotAndResetPasswordWithSimulatedMailbox(CapturedOutput output) throws Exception {
        String email = registerPatient();
        Session old = login(email, "Senha@2026");

        Res unknown = post("/api/v1/auth/password/forgot", Map.of("email", "ninguem@exemplo.com"), null, null);
        Res known = post("/api/v1/auth/password/forgot", Map.of("email", email), null, null);
        assertThat(unknown.status()).isEqualTo(202);
        assertThat(known.status()).isEqualTo(202);
        assertThat(known.data()).isEqualTo(unknown.data());
        assertThat(known.raw()).doesNotContain("token");

        Res inbox = get("/api/v1/dev/mailbox?email=" + email, null);
        String code = inbox.data().get(0).path("token").asString();
        assertThat(code).isNotBlank();

        Res reset = post("/api/v1/auth/password/reset", Map.of("token", code, "newPassword", "NovaSenha@2027"), null, null);
        assertThat(reset.status()).as(reset.raw()).isEqualTo(200);

        assertThat(get("/api/v1/auth/me", old.accessToken()).status()).as("sessões antigas encerradas").isEqualTo(401);
        assertThat(post("/api/v1/auth/login", Map.of("email", email, "password", "Senha@2026"), null, null).status()).isEqualTo(401);
        login(email, "NovaSenha@2027");

        Res again = post("/api/v1/auth/password/reset", Map.of("token", code, "newPassword", "Outra@2028"), null, null);
        assertThat(again.status()).isEqualTo(400);
        assertThat(again.errorCode()).isEqualTo("INVALID_RESET_TOKEN");

        assertThat(output.getAll()).as("logs sem segredos")
                .doesNotContain(code, "NovaSenha@2027", "Senha@2026", old.accessToken(), old.refreshToken());
    }

    @Test
    void changePasswordKeepsCurrentSessionAndEndsOthers() throws Exception {
        String email = registerPatient();
        Session other = login(email, "Senha@2026");
        Session current = login(email, "Senha@2026");

        Res wrong = post("/api/v1/users/me/password", Map.of("currentPassword", "errada1", "newPassword", "Trocada@2027"),
                current.accessToken(), null);
        assertThat(wrong.status()).isEqualTo(422);
        assertThat(wrong.errorCode()).isEqualTo("INVALID_CURRENT_PASSWORD");

        Res ok = post("/api/v1/users/me/password", Map.of("currentPassword", "Senha@2026", "newPassword", "Trocada@2027"),
                current.accessToken(), null);
        assertThat(ok.status()).isEqualTo(200);
        assertThat(get("/api/v1/auth/me", current.accessToken()).status()).isEqualTo(200);
        assertThat(get("/api/v1/auth/me", other.accessToken()).status()).isEqualTo(401);
    }

    @Test
    void accountLocksAfterRepeatedFailures() throws Exception {
        String email = registerPatient();
        for (int i = 0; i < 5; i++) {
            assertThat(post("/api/v1/auth/login", Map.of("email", email, "password", "errada" + i), null, null).status())
                    .isEqualTo(401);
        }
        Res locked = post("/api/v1/auth/login", Map.of("email", email, "password", "Senha@2026"), null, null);
        assertThat(locked.status()).as("senha certa, mas conta bloqueada").isEqualTo(401);
        assertThat(locked.errorCode()).isEqualTo("INVALID_CREDENTIALS");

        jdbc.update("UPDATE users SET locked_until = now() - interval '1 minute' WHERE email = ?", email);
        login(email, "Senha@2026");
    }

    @Test
    void forgedOrSessionlessTokensAreRejected() throws Exception {
        // Assinado com a chave certa, mas sem sessão (ex.: alguém que obteve a chave não consegue
        // fabricar sessão no banco) e com perfil ADMIN.
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder().issuer("viva-saude-api").issuedAt(now).expiresAt(now.plusSeconds(600))
                .subject(MARINA_ID).claim("role", "ADMIN").claim("name", "X").build();
        String noSid = encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
        assertThat(get("/api/v1/admin/users", noSid).status()).isEqualTo(401);

        // Sessão de outro usuário reaproveitada com outro "sub".
        Session marina = login(MARINA, DEMO_PASSWORD);
        String sid = jdbc.queryForObject("SELECT id::text FROM user_sessions WHERE user_id = ?::uuid ORDER BY created_at DESC LIMIT 1",
                String.class, MARINA_ID);
        JwtClaimsSet stolen = JwtClaimsSet.builder().issuer("viva-saude-api").issuedAt(now).expiresAt(now.plusSeconds(600))
                .subject(UUID.randomUUID().toString()).claim("role", "ADMIN").claim("sid", sid).build();
        String swapped = encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), stolen)).getTokenValue();
        assertThat(get("/api/v1/admin/users", swapped).status()).isEqualTo(401);

        String tampered = marina.accessToken().substring(0, marina.accessToken().length() - 3) + "abc";
        assertThat(get("/api/v1/auth/me", tampered).status()).isEqualTo(401);
    }
}
