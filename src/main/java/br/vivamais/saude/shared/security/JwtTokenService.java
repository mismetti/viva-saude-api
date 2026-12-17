package br.vivamais.saude.shared.security;

import br.vivamais.saude.shared.config.AppProperties;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/**
 * Emite access tokens. O token carrega só o mínimo (id, perfil, nome e id da sessão):
 * nenhum dado de saúde, CPF ou e-mail vai no JWT, que é apenas assinado, não criptografado.
 */
@Service
public class JwtTokenService {

    public static final String CLAIM_ROLE = "role";
    public static final String CLAIM_NAME = "name";
    /** Id da sessão de login. Sem ele (ou com a sessão revogada) o token é recusado. */
    public static final String CLAIM_SESSION = "sid";

    private final JwtEncoder encoder;
    private final Clock clock;
    private final String issuer;
    private final Duration ttl;

    public JwtTokenService(JwtEncoder encoder, Clock clock, AppProperties props) {
        this.encoder = encoder;
        this.clock = clock;
        this.issuer = props.security().jwt().issuer();
        this.ttl = props.security().jwt().ttl();
    }

    public IssuedToken issue(UUID userId, String role, String displayName, UUID sessionId) {
        Instant now = clock.instant();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(issuer)
                .issuedAt(now)
                .expiresAt(now.plus(ttl))
                .subject(userId.toString())
                .id(UUID.randomUUID().toString())
                .claim(CLAIM_ROLE, role)
                .claim(CLAIM_NAME, displayName)
                .claim(CLAIM_SESSION, sessionId.toString())
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        String token = encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return new IssuedToken(token, ttl.toSeconds());
    }

    public record IssuedToken(String value, long expiresInSeconds) {
        @Override
        public String toString() {
            return "IssuedToken[***]";
        }
    }
}
