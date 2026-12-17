package br.vivamais.saude.modules.auth.service;

import br.vivamais.saude.modules.auth.entity.RefreshToken;
import br.vivamais.saude.modules.auth.entity.SessionRevocationReason;
import br.vivamais.saude.modules.auth.entity.UserSession;
import br.vivamais.saude.modules.auth.repository.RefreshTokenRepository;
import br.vivamais.saude.modules.auth.repository.UserSessionRepository;
import br.vivamais.saude.modules.privacy.service.IpHasher;
import br.vivamais.saude.shared.config.AppProperties;
import br.vivamais.saude.shared.exception.ApiException;
import br.vivamais.saude.shared.security.OpaqueTokens;
import br.vivamais.saude.shared.security.SessionRegistry;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Sessões de login e refresh tokens rotativos.
 * <ul>
 *   <li>Cada login abre uma sessão com validade absoluta ({@code session-max-age}).</li>
 *   <li>Cada renovação consome o refresh token atual e emite outro (uso único).</li>
 *   <li>Reapresentar um refresh token já consumido indica vazamento: a sessão inteira é revogada.</li>
 * </ul>
 */
@Service
public class SessionService implements SessionRegistry {

    private final UserSessionRepository sessions;
    private final RefreshTokenRepository refreshTokens;
    private final IpHasher ipHasher;
    private final Clock clock;
    private final AppProperties.Refresh config;

    public SessionService(UserSessionRepository sessions, RefreshTokenRepository refreshTokens, IpHasher ipHasher,
                          Clock clock, AppProperties props) {
        this.sessions = sessions;
        this.refreshTokens = refreshTokens;
        this.ipHasher = ipHasher;
        this.clock = clock;
        this.config = props.security().refresh();
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isActive(UUID sessionId, UUID userId) {
        return sessions.isActive(sessionId, userId, clock.instant());
    }

    /** Abre uma sessão e emite o primeiro refresh token. */
    @Transactional(propagation = Propagation.MANDATORY)
    public OpenedSession open(UUID userId, String clientIp) {
        Instant now = clock.instant();
        UserSession session = sessions.save(new UserSession(userId, now, now.plus(config.sessionMaxAge()),
                ipHasher.hash(clientIp)));
        return issueRefresh(session, now);
    }

    /**
     * Consome o refresh token e emite o próximo. Não lança exceção (para não marcar a transação para
     * rollback e desfazer a revogação): o resultado diz se deu certo, se o token era inválido ou se foi
     * reapresentado depois de usado — neste último caso a sessão inteira é revogada.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public Rotation rotate(String rawToken) {
        Instant now = clock.instant();
        Optional<RefreshToken> found = refreshTokens.findByHashForUpdate(OpaqueTokens.hash(rawToken));
        Optional<UserSession> owner = found.flatMap(t -> sessions.findById(t.getSessionId()));
        if (found.isEmpty() || owner.isEmpty()) {
            return Rotation.invalid();
        }
        RefreshToken current = found.get();
        UserSession session = owner.get();

        if (current.isUsed()) {
            boolean wasActive = session.isActive(now);
            session.revoke(now, SessionRevocationReason.REFRESH_TOKEN_REUSE);
            return new Rotation(session.getUserId(), session.getId(), null, wasActive);
        }
        if (current.isExpired(now) || !session.isActive(now)) {
            return Rotation.invalid();
        }
        current.markUsed(now);
        session.touch(now);
        return new Rotation(session.getUserId(), session.getId(), issueRefresh(session, now), false);
    }

    /** Sessão a que pertence um refresh token (sem consumi-lo). Usado no logout só com cookie. */
    @Transactional(readOnly = true)
    public Optional<UUID> sessionOf(String rawToken) {
        return refreshTokens.findByHash(OpaqueTokens.hash(rawToken)).map(RefreshToken::getSessionId);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<UserSession> revoke(UUID sessionId, SessionRevocationReason reason) {
        Instant now = clock.instant();
        return sessions.findById(sessionId).map(s -> {
            s.revoke(now, reason);
            return s;
        });
    }

    /** Encerra todas as sessões do usuário, exceto {@code keepSessionId} (pode ser {@code null}). */
    @Transactional(propagation = Propagation.MANDATORY)
    public int revokeAll(UUID userId, SessionRevocationReason reason, UUID keepSessionId) {
        return sessions.revokeAllOfUser(userId, clock.instant(), reason.name(), keepSessionId);
    }

    private OpenedSession issueRefresh(UserSession session, Instant now) {
        String raw = OpaqueTokens.generate();
        Instant expiresAt = now.plus(config.ttl());
        if (expiresAt.isAfter(session.getExpiresAt())) {
            expiresAt = session.getExpiresAt();
        }
        refreshTokens.save(new RefreshToken(session.getId(), OpaqueTokens.hash(raw), now, expiresAt));
        return new OpenedSession(session.getId(), raw, expiresAt);
    }

    /** Sessão aberta: o refresh token em claro só existe aqui, a caminho do cookie. */
    public record OpenedSession(UUID sessionId, String refreshToken, Instant refreshExpiresAt) {
        @Override
        public String toString() {
            return "OpenedSession[sessionId=" + sessionId + ", refreshToken=***]";
        }
    }

    /** Resultado da renovação. {@code reuseDetected} indica token reapresentado (sessão revogada agora). */
    public record Rotation(UUID userId, UUID sessionId, OpenedSession next, boolean reuseDetected) {
        static Rotation invalid() {
            return new Rotation(null, null, null, false);
        }

        public boolean succeeded() {
            return next != null;
        }
    }

    public static class InvalidRefreshTokenException extends ApiException {
        public InvalidRefreshTokenException() {
            super(HttpStatus.UNAUTHORIZED, "INVALID_REFRESH_TOKEN", "Sessão expirada. Entre novamente.");
        }
    }
}
