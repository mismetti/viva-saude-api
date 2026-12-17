package br.vivamais.saude.modules.auth.service;

import br.vivamais.saude.modules.auth.dto.AuthDtos.ChangePasswordRequest;
import br.vivamais.saude.modules.auth.dto.AuthDtos.ResetPasswordRequest;
import br.vivamais.saude.modules.auth.entity.PasswordResetToken;
import br.vivamais.saude.modules.auth.entity.PasswordResetToken.Purpose;
import br.vivamais.saude.modules.auth.entity.SessionRevocationReason;
import br.vivamais.saude.modules.auth.entity.User;
import br.vivamais.saude.modules.auth.repository.PasswordResetTokenRepository;
import br.vivamais.saude.modules.auth.repository.UserRepository;
import br.vivamais.saude.modules.auth.service.mail.PasswordMail;
import br.vivamais.saude.modules.auth.service.mail.PasswordMailSender;
import br.vivamais.saude.modules.privacy.entity.AuditAction;
import br.vivamais.saude.modules.privacy.entity.AuditOutcome;
import br.vivamais.saude.modules.privacy.service.AuditService;
import br.vivamais.saude.modules.privacy.service.AuditService.AuditEntry;
import br.vivamais.saude.shared.config.AppProperties;
import br.vivamais.saude.shared.exception.ApiException;
import br.vivamais.saude.shared.exception.Exceptions.BusinessRuleException;
import br.vivamais.saude.shared.exception.Exceptions.NotFoundException;
import br.vivamais.saude.shared.security.CurrentUser;
import br.vivamais.saude.shared.security.OpaqueTokens;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

/** Recuperação (simulada), redefinição e troca de senha, e convites de contas criadas por ADMIN. */
@Service
public class PasswordService {

    /** Resposta única do "esqueci minha senha", exista ou não a conta. */
    public static final String FORGOT_MESSAGE =
            "Se houver uma conta ativa com este e-mail, enviaremos as instruções para redefinir a senha.";

    private final UserRepository users;
    private final PasswordResetTokenRepository resetTokens;
    private final PasswordEncoder passwordEncoder;
    private final SessionService sessions;
    private final PasswordMailSender mailSender;
    private final AuditService audit;
    private final Clock clock;
    private final AppProperties.Password config;

    public PasswordService(UserRepository users, PasswordResetTokenRepository resetTokens,
                           PasswordEncoder passwordEncoder, SessionService sessions, PasswordMailSender mailSender,
                           AuditService audit, Clock clock, AppProperties props) {
        this.users = users;
        this.resetTokens = resetTokens;
        this.passwordEncoder = passwordEncoder;
        this.sessions = sessions;
        this.mailSender = mailSender;
        this.audit = audit;
        this.clock = clock;
        this.config = props.security().password();
    }

    /** "Esqueci minha senha". Sempre a mesma resposta, para não revelar quais e-mails têm conta. */
    @Transactional
    public String forgot(String email, String clientIp) {
        users.findByEmailIgnoreCase(email.trim()).filter(User::isActive).ifPresentOrElse(user -> {
            issue(user, Purpose.RESET, config.resetTtl());
            audit.record(AuditEntry.of(AuditAction.PASSWORD_RESET_REQUESTED, AuditOutcome.SUCCESS)
                    .subject(user.getId()).ip(clientIp));
        }, () -> audit.record(AuditEntry.of(AuditAction.PASSWORD_RESET_REQUESTED, AuditOutcome.FAILURE).ip(clientIp)));
        return FORGOT_MESSAGE;
    }

    /** Convite: a pessoa define a própria senha com o código recebido. */
    @Transactional
    public void invite(User user) {
        issue(user, Purpose.INVITATION, config.invitationTtl());
    }

    /** Define a nova senha com o código de redefinição/convite e encerra todas as sessões abertas. */
    @Transactional
    public void reset(ResetPasswordRequest request, String clientIp) {
        Instant now = clock.instant();
        PasswordResetToken token = resetTokens.findByHashForUpdate(OpaqueTokens.hash(request.token().trim()))
                .filter(t -> t.isUsable(now))
                .orElseThrow(InvalidResetTokenException::new);
        User user = users.findById(token.getUserId()).filter(User::isActive)
                .orElseThrow(InvalidResetTokenException::new);

        token.markUsed(now);
        resetTokens.invalidateOpenTokens(user.getId(), now);
        user.changePassword(passwordEncoder.encode(request.newPassword()), now);
        sessions.revokeAll(user.getId(), SessionRevocationReason.PASSWORD_RESET, null);
        audit.record(AuditEntry.of(AuditAction.PASSWORD_RESET, AuditOutcome.SUCCESS)
                .subject(user.getId()).ip(clientIp).detail("purpose", token.getPurpose().name()));
    }

    /** Troca de senha pelo próprio usuário. Mantém a sessão atual e encerra as demais. */
    @Transactional
    public void change(CurrentUser current, ChangePasswordRequest request, String clientIp) {
        User user = users.findById(current.id()).filter(User::isActive)
                .orElseThrow(() -> new NotFoundException("Usuário"));
        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            audit.record(AuditEntry.of(AuditAction.PASSWORD_CHANGED, AuditOutcome.FAILURE)
                    .actor(user.getId(), user.getRole().name()).subject(user.getId()).ip(clientIp));
            throw new BusinessRuleException("INVALID_CURRENT_PASSWORD", "A senha atual não confere.");
        }
        if (passwordEncoder.matches(request.newPassword(), user.getPasswordHash())) {
            throw new BusinessRuleException("PASSWORD_REUSED", "A nova senha deve ser diferente da atual.");
        }
        user.changePassword(passwordEncoder.encode(request.newPassword()), clock.instant());
        int others = sessions.revokeAll(user.getId(), SessionRevocationReason.PASSWORD_CHANGED, current.sessionId());
        audit.record(AuditEntry.of(AuditAction.PASSWORD_CHANGED, AuditOutcome.SUCCESS)
                .actor(user.getId(), user.getRole().name()).subject(user.getId()).ip(clientIp)
                .detail("otherSessionsRevoked", others));
    }

    private void issue(User user, Purpose purpose, Duration ttl) {
        Instant now = clock.instant();
        resetTokens.invalidateOpenTokens(user.getId(), now);
        String raw = OpaqueTokens.generate();
        Instant expiresAt = now.plus(ttl);
        resetTokens.save(new PasswordResetToken(user.getId(), OpaqueTokens.hash(raw), purpose, now, expiresAt));
        mailSender.send(new PasswordMail(user.getId(), user.getEmail(), user.getFullName(), purpose, raw, expiresAt));
    }

    public static class InvalidResetTokenException extends ApiException {
        public InvalidResetTokenException() {
            super(HttpStatus.BAD_REQUEST, "INVALID_RESET_TOKEN", "Código de redefinição inválido ou expirado.");
        }
    }
}
