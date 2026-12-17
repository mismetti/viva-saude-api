package br.vivamais.saude.modules.auth;

import br.vivamais.saude.modules.auth.entity.RefreshToken;
import br.vivamais.saude.modules.auth.entity.UserSession;
import br.vivamais.saude.modules.auth.repository.RefreshTokenRepository;
import br.vivamais.saude.modules.auth.repository.UserSessionRepository;
import br.vivamais.saude.modules.auth.service.SessionService;
import br.vivamais.saude.modules.auth.service.SessionService.Rotation;
import br.vivamais.saude.modules.privacy.service.IpHasher;
import br.vivamais.saude.shared.security.JwtTokenServiceTestSupport;
import br.vivamais.saude.shared.security.OpaqueTokens;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class SessionServiceTest {

    static final Instant NOW = Instant.parse("2026-12-17T12:00:00Z");

    @Mock UserSessionRepository sessions;
    @Mock RefreshTokenRepository refreshTokens;

    SessionService service;
    UUID userId = UUID.randomUUID();
    UserSession session;

    @BeforeEach
    void setUp() {
        var props = JwtTokenServiceTestSupport.props();
        service = new SessionService(sessions, refreshTokens, new IpHasher(props), Clock.fixed(NOW, ZoneOffset.UTC), props);
        session = new UserSession(userId, NOW.minus(Duration.ofHours(1)), NOW.plus(Duration.ofDays(29)), null);
        org.springframework.test.util.ReflectionTestUtils.setField(session, "id", UUID.randomUUID());
        when(sessions.save(any())).thenAnswer(inv -> {
            UserSession s = inv.getArgument(0);
            org.springframework.test.util.ReflectionTestUtils.setField(s, "id", UUID.randomUUID());
            return s;
        });
        when(sessions.findById(session.getId())).thenReturn(Optional.of(session));
        when(refreshTokens.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void openStoresOnlyTheHashOfTheRefreshToken() {
        var opened = service.open(userId, "10.0.0.1");

        ArgumentCaptor<RefreshToken> saved = ArgumentCaptor.forClass(RefreshToken.class);
        verify(refreshTokens).save(saved.capture());
        assertThat(opened.refreshToken()).hasSizeGreaterThanOrEqualTo(43);
        assertThat(org.springframework.test.util.ReflectionTestUtils.getField(saved.getValue(), "tokenHash"))
                .isEqualTo(OpaqueTokens.hash(opened.refreshToken()))
                .isNotEqualTo(opened.refreshToken());
        assertThat(opened.refreshExpiresAt()).isEqualTo(NOW.plus(Duration.ofDays(7)));
    }

    @Test
    void rotationConsumesTokenAndIssuesAnother() {
        RefreshToken current = new RefreshToken(session.getId(), OpaqueTokens.hash("old"), NOW.minusSeconds(60), NOW.plus(Duration.ofDays(7)));
        when(refreshTokens.findByHashForUpdate(OpaqueTokens.hash("old"))).thenReturn(Optional.of(current));

        Rotation r = service.rotate("old");

        assertThat(r.succeeded()).isTrue();
        assertThat(r.next().refreshToken()).isNotEqualTo("old");
        assertThat(current.isUsed()).isTrue();
    }

    @Test
    void reusingAConsumedTokenRevokesTheWholeSession() {
        RefreshToken used = new RefreshToken(session.getId(), OpaqueTokens.hash("old"), NOW.minusSeconds(60), NOW.plus(Duration.ofDays(7)));
        used.markUsed(NOW.minusSeconds(30));
        when(refreshTokens.findByHashForUpdate(anyString())).thenReturn(Optional.of(used));

        Rotation r = service.rotate("old");

        assertThat(r.succeeded()).isFalse();
        assertThat(r.reuseDetected()).isTrue();
        assertThat(session.isActive(NOW)).isFalse();
        assertThat(session.getRevokedReason()).isEqualTo("REFRESH_TOKEN_REUSE");
    }

    @Test
    void unknownOrExpiredTokenIsRejected() {
        when(refreshTokens.findByHashForUpdate(anyString())).thenReturn(Optional.empty());
        assertThat(service.rotate("x").succeeded()).isFalse();

        RefreshToken expired = new RefreshToken(session.getId(), "h", NOW.minus(Duration.ofDays(8)), NOW.minusSeconds(1));
        when(refreshTokens.findByHashForUpdate(anyString())).thenReturn(Optional.of(expired));
        Rotation r = service.rotate("y");
        assertThat(r.succeeded()).isFalse();
        assertThat(r.reuseDetected()).isFalse();
        assertThat(session.isActive(NOW)).as("token vencido não derruba a sessão").isTrue();
    }

    @Test
    void refreshNeverOutlivesTheSession() {
        UserSession almostOver = new UserSession(userId, NOW.minus(Duration.ofDays(29)), NOW.plus(Duration.ofHours(2)), null);
        org.springframework.test.util.ReflectionTestUtils.setField(almostOver, "id", UUID.randomUUID());
        when(sessions.findById(almostOver.getId())).thenReturn(Optional.of(almostOver));
        RefreshToken current = new RefreshToken(almostOver.getId(), "h", NOW.minusSeconds(60), NOW.plus(Duration.ofHours(2)));
        when(refreshTokens.findByHashForUpdate(anyString())).thenReturn(Optional.of(current));

        assertThat(service.rotate("z").next().refreshExpiresAt()).isEqualTo(NOW.plus(Duration.ofHours(2)));
    }
}
