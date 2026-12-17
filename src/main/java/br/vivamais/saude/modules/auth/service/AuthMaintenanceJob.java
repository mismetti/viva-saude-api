package br.vivamais.saude.modules.auth.service;

import br.vivamais.saude.modules.auth.repository.PasswordResetTokenRepository;
import br.vivamais.saude.modules.auth.repository.UserSessionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

/** Limpeza diária de sessões encerradas e códigos vencidos (minimização de dados). */
@Component
public class AuthMaintenanceJob {

    private static final Logger log = LoggerFactory.getLogger(AuthMaintenanceJob.class);
    private static final Duration RETENTION = Duration.ofDays(7);

    private final UserSessionRepository sessions;
    private final PasswordResetTokenRepository resetTokens;
    private final Clock clock;

    public AuthMaintenanceJob(UserSessionRepository sessions, PasswordResetTokenRepository resetTokens, Clock clock) {
        this.sessions = sessions;
        this.resetTokens = resetTokens;
        this.clock = clock;
    }

    @Scheduled(cron = "${app.security.cleanup-cron:0 30 3 * * *}", zone = "UTC")
    @Transactional
    public void purge() {
        Instant before = clock.instant().minus(RETENTION);
        int s = sessions.deleteFinishedBefore(before);
        int t = resetTokens.deleteExpiredBefore(before);
        log.info("Limpeza de autenticação: {} sessões e {} códigos de redefinição removidos.", s, t);
    }
}
