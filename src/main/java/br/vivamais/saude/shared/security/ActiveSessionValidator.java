package br.vivamais.saude.shared.security;

import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2ErrorCodes;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.UUID;

/**
 * Recusa o access token se a sessão dele foi encerrada (logout, troca de senha, conta desativada,
 * mudança de perfil, reuso de refresh token). É o que torna o logout imediato com JWT.
 */
public class ActiveSessionValidator implements OAuth2TokenValidator<Jwt> {

    private static final OAuth2TokenValidatorResult INVALID = OAuth2TokenValidatorResult.failure(
            new OAuth2Error(OAuth2ErrorCodes.INVALID_TOKEN, "Sessão encerrada ou inválida.", null));

    private final SessionRegistry sessions;

    public ActiveSessionValidator(SessionRegistry sessions) {
        this.sessions = sessions;
    }

    @Override
    public OAuth2TokenValidatorResult validate(Jwt jwt) {
        try {
            String sid = jwt.getClaimAsString(JwtTokenService.CLAIM_SESSION);
            if (sid == null || jwt.getSubject() == null) {
                return INVALID;
            }
            return sessions.isActive(UUID.fromString(sid), UUID.fromString(jwt.getSubject()))
                    ? OAuth2TokenValidatorResult.success()
                    : INVALID;
        } catch (IllegalArgumentException malformed) {
            return INVALID;
        }
    }
}
