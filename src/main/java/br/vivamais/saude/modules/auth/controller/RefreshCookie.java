package br.vivamais.saude.modules.auth.controller;

import br.vivamais.saude.shared.config.AppProperties;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

/**
 * Cookie do refresh token: HttpOnly (fora do alcance de JavaScript/XSS), SameSite=Strict (não vai em
 * requisições de outros sites), Secure em produção e Path restrito a /api/v1/auth.
 */
@Component
public class RefreshCookie {

    private final AppProperties.Refresh config;
    private final Clock clock;

    public RefreshCookie(AppProperties props, Clock clock) {
        this.config = props.security().refresh();
        this.clock = clock;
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
