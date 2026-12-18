package br.vivamais.saude.modules.auth.controller;

import br.vivamais.saude.shared.config.AppProperties;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Set;

/**
 * Cookie do refresh token: HttpOnly (fora do alcance de JavaScript/XSS), Secure em produção e Path restrito
 * a /api/v1/auth. SameSite=Strict por padrão; None só quando o front fica em outro domínio. Nesse caso,
 * o CORS da API recusa qualquer origem fora da lista, então outro site não consegue usar o cookie.
 */
@Component
public class RefreshCookie {

    private final AppProperties.Refresh config;
    private final Clock clock;

    public RefreshCookie(AppProperties props, Clock clock) {
        this.config = props.security().refresh();
        this.clock = clock;
        String sameSite = config.cookieSameSite();
        if (!Set.of("Strict", "Lax", "None").contains(sameSite)) {
            throw new IllegalStateException("REFRESH_COOKIE_SAME_SITE deve ser Strict, Lax ou None (recebido: " + sameSite + ").");
        }
        if ("None".equals(sameSite) && !config.cookieSecure()) {
            // Navegadores descartam SameSite=None sem Secure: a sessão cairia em silêncio.
            throw new IllegalStateException("REFRESH_COOKIE_SAME_SITE=None exige REFRESH_COOKIE_SECURE=true (HTTPS).");
        }
    }

    public String name() {
        return config.cookieName();
    }

    public String issue(String token, Instant expiresAt) {
        Duration maxAge = Duration.between(clock.instant(), expiresAt);
        return base(token).maxAge(maxAge.isNegative() ? Duration.ZERO : maxAge).build().toString();
    }

    public String clear() {
        return base("").maxAge(Duration.ZERO).build().toString();
    }

    public String read(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        for (Cookie c : cookies) {
            if (config.cookieName().equals(c.getName())) {
                return c.getValue();
            }
        }
        return null;
    }

    private ResponseCookie.ResponseCookieBuilder base(String value) {
        return ResponseCookie.from(config.cookieName(), value)
                .httpOnly(true)
                .secure(config.cookieSecure())
                .sameSite(config.cookieSameSite())
                .path(config.cookiePath());
    }
}
