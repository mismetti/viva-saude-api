package br.vivamais.saude.shared.security;

import br.vivamais.saude.modules.auth.entity.Permission;
import br.vivamais.saude.modules.auth.entity.Role;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Claim {@code role} → autoridades {@code ROLE_<PERFIL>} e uma por {@link Permission} do perfil.
 * As permissões vêm do código do servidor, não do token. Perfil desconhecido → nenhuma autoridade.
 */
public class RoleAuthoritiesConverter implements Converter<Jwt, Collection<GrantedAuthority>> {

    @Override
    public Collection<GrantedAuthority> convert(Jwt jwt) {
        Role role = Role.parse(jwt.getClaimAsString(JwtTokenService.CLAIM_ROLE));
        if (role == null) {
            return List.of();
        }
        List<GrantedAuthority> authorities = new ArrayList<>();
        authorities.add(new SimpleGrantedAuthority("ROLE_" + role.name()));
        role.permissions().forEach(p -> authorities.add(new SimpleGrantedAuthority(p.name())));
        return authorities;
    }
}
