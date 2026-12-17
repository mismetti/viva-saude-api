package br.vivamais.saude.shared.security;

import br.vivamais.saude.modules.auth.entity.Role;
import br.vivamais.saude.shared.config.AppProperties;
import br.vivamais.saude.shared.config.AppProperties.Cors;
import br.vivamais.saude.shared.config.AppProperties.Jwt;
import br.vivamais.saude.shared.config.AppProperties.Login;
import br.vivamais.saude.shared.config.AppProperties.Password;
import br.vivamais.saude.shared.config.AppProperties.Privacy;
import br.vivamais.saude.shared.config.AppProperties.Refresh;
import br.vivamais.saude.shared.config.AppProperties.Security;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Emissão e validação reais de JWT, sem subir o Spring. */
class JwtTokenServiceTest {

    static final String SECRET = "test-secret-with-at-least-32-bytes-0123456789";

    public static AppProperties props(String secret, Duration ttl) {
        return new AppProperties(
                new Security(new Jwt(secret, "viva-saude-api", ttl), new Cors(List.of()),
                        new Refresh(Duration.ofDays(7), Duration.ofDays(30), "vs_refresh", "/api/v1/auth", false, "Strict"),
                        new Login(5, Duration.ofMinutes(15)),
                        new Password(4, Duration.ofMinutes(30), Duration.ofDays(3), false)),
                new Privacy(10, null));
    }

    @Test
    void issuedTokenCarriesSubjectRoleAndSession() {
        JwtConfig cfg = new JwtConfig();
        AppProperties p = props(SECRET, Duration.ofMinutes(15));
        var key = cfg.jwtSecretKey(p);
        var service = new JwtTokenService(cfg.jwtEncoder(key), Clock.systemUTC(), p);
        UUID id = UUID.randomUUID();
        UUID sid = UUID.randomUUID();

        var token = service.issue(id, "PROFISSIONAL_SAUDE", "Dra. Ana Ribeiro", sid);
        var jwt = JwtConfig.decoder(key, p).decode(token.value());

        assertThat(token.expiresInSeconds()).isEqualTo(900);
        CurrentUser user = CurrentUser.from(jwt);
        assertThat(user.id()).isEqualTo(id);
        assertThat(user.role()).isEqualTo(Role.PROFISSIONAL_SAUDE);
        assertThat(user.sessionId()).isEqualTo(sid);
        assertThat(token.toString()).doesNotContain(token.value());
    }

    @Test
    void revokedSessionMakesTokenInvalid() {
        JwtConfig cfg = new JwtConfig();
        AppProperties p = props(SECRET, Duration.ofMinutes(15));
        var key = cfg.jwtSecretKey(p);
        String token = new JwtTokenService(cfg.jwtEncoder(key), Clock.systemUTC(), p)
                .issue(UUID.randomUUID(), "PACIENTE", "X", UUID.randomUUID()).value();

        JwtDecoder active = cfg.jwtDecoder(key, p, (sid, uid) -> true);
        JwtDecoder revoked = cfg.jwtDecoder(key, p, (sid, uid) -> false);

        assertThat(active.decode(token).getSubject()).isNotNull();
        assertThatThrownBy(() -> revoked.decode(token)).isInstanceOf(JwtException.class);
    }

    @Test
    void expiredTokenIsRejected() {
        JwtConfig cfg = new JwtConfig();
        AppProperties p = props(SECRET, Duration.ofMinutes(5));
        var key = cfg.jwtSecretKey(p);
        Clock past = Clock.fixed(Instant.now().minus(Duration.ofHours(2)), ZoneOffset.UTC);
        String token = new JwtTokenService(cfg.jwtEncoder(key), past, p)
                .issue(UUID.randomUUID(), "PACIENTE", "X", UUID.randomUUID()).value();

        assertThatThrownBy(() -> JwtConfig.decoder(key, p).decode(token)).isInstanceOf(JwtException.class);
    }

    @Test
    void tokenSignedWithAnotherSecretIsRejected() {
        JwtConfig cfg = new JwtConfig();
        AppProperties a = props(SECRET, Duration.ofMinutes(5));
        AppProperties b = props("another-secret-with-at-least-32-bytes-xyz", Duration.ofMinutes(5));
        String token = new JwtTokenService(cfg.jwtEncoder(cfg.jwtSecretKey(a)), Clock.systemUTC(), a)
                .issue(UUID.randomUUID(), "ADMIN", "X", UUID.randomUUID()).value();

        assertThatThrownBy(() -> JwtConfig.decoder(cfg.jwtSecretKey(b), b).decode(token)).isInstanceOf(JwtException.class);
    }

    @Test
    void roleBecomesRoleAndPermissionAuthorities() {
        JwtConfig cfg = new JwtConfig();
        AppProperties p = props(SECRET, Duration.ofMinutes(5));
        var key = cfg.jwtSecretKey(p);
        var service = new JwtTokenService(cfg.jwtEncoder(key), Clock.systemUTC(), p);
        var converter = new RoleAuthoritiesConverter();

        var gestor = JwtConfig.decoder(key, p).decode(service.issue(UUID.randomUUID(), "GESTOR", "G", UUID.randomUUID()).value());
        var legacy = JwtConfig.decoder(key, p).decode(service.issue(UUID.randomUUID(), "MANAGER", "M", UUID.randomUUID()).value());

        assertThat(converter.convert(gestor)).extracting(GrantedAuthority::getAuthority)
                .containsExactlyInAnyOrder("ROLE_GESTOR", "INDICATORS_READ", "HEALTH_INDICATORS_READ", "CARE_ACCESS_MANAGE",
                        "PATIENT_REGISTRATION_MANAGE");
        assertThat(converter.convert(legacy)).isEmpty();
    }

    @Test
    void shortSecretFailsFast() {
        assertThatThrownBy(() -> JwtConfig.secretKey("curto")).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> JwtConfig.secretKey(null)).isInstanceOf(IllegalStateException.class);
    }
}
