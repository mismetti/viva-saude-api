package br.vivamais.saude.shared.security;

import br.vivamais.saude.modules.auth.entity.Permission;
import br.vivamais.saude.modules.auth.entity.Role;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.UUID;

/**
 * Usuário autenticado, extraído do token já validado (assinatura, validade e sessão ativa).
 * É a única fonte de identidade para autorização: ids enviados pelo cliente nunca a substituem.
 */
public record CurrentUser(UUID id, Role role, String name, UUID sessionId) {

    public static CurrentUser from(Jwt jwt) {
        String sid = jwt.getClaimAsString(JwtTokenService.CLAIM_SESSION);
        return new CurrentUser(
                UUID.fromString(jwt.getSubject()),
                Role.parse(jwt.getClaimAsString(JwtTokenService.CLAIM_ROLE)),
                jwt.getClaimAsString(JwtTokenService.CLAIM_NAME),
                sid == null ? null : UUID.fromString(sid));
    }

    public boolean has(Permission permission) {
        return role != null && role.has(permission);
    }

    public boolean is(Role r) {
        return role == r;
    }
}
