package br.vivamais.saude.shared.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;
import java.util.List;

/** Propriedades {@code app.*}, validadas na subida: a aplicação não inicia com configuração insegura. */
@Validated
@ConfigurationProperties(prefix = "app")
public record AppProperties(@Valid @NotNull Security security, @Valid @NotNull Privacy privacy) {

    public record Security(
            @Valid @NotNull Jwt jwt,
            @Valid @NotNull Cors cors,
            @Valid @NotNull Refresh refresh,
            @Valid @NotNull Login login,
            @Valid @NotNull Password password) {
    }

    /** Access token (JWT). {@code ttl} é a validade do access token. */
    public record Jwt(
            @NotBlank(message = "Defina JWT_SECRET") String secret,
            @NotBlank String issuer,
            @NotNull Duration ttl) {
    }

    public record Cors(List<String> allowedOrigins) {
        public Cors {
            allowedOrigins = allowedOrigins == null ? List.of() : List.copyOf(allowedOrigins);
        }
    }

    /** Refresh token rotativo, entregue em cookie HttpOnly. */
    public record Refresh(
            @NotNull Duration ttl,
            @NotNull Duration sessionMaxAge,
            @NotBlank String cookieName,
            @NotBlank String cookiePath,
            boolean cookieSecure,
            @NotBlank String cookieSameSite) {
    }

    /** Bloqueio temporário após tentativas seguidas de login com senha errada. */
    public record Login(@Min(1) int maxFailedAttempts, @NotNull Duration lockDuration) {
    }

    public record Password(
            @Min(4) @Max(31) int bcryptStrength,
            @NotNull Duration resetTtl,
            @NotNull Duration invitationTtl,
            boolean simulatedMailbox) {
    }

    public record Privacy(@Min(2) int minGroupSize, String auditIpPepper) {
    }
}
