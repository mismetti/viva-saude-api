package br.vivamais.saude.modules.auth.service;

import br.vivamais.saude.modules.auth.dto.AuthDtos.LoginRequest;
import br.vivamais.saude.modules.auth.dto.AuthDtos.RegisterRequest;
import br.vivamais.saude.modules.auth.dto.AuthDtos.TokenResponse;
import br.vivamais.saude.modules.auth.dto.UserDtos.UserResponse;
import br.vivamais.saude.modules.auth.entity.Role;
import br.vivamais.saude.modules.auth.entity.SessionRevocationReason;
import br.vivamais.saude.modules.auth.entity.User;
import br.vivamais.saude.modules.auth.mapper.UserMapper;
import br.vivamais.saude.modules.auth.repository.UserRepository;
import br.vivamais.saude.modules.auth.service.SessionService.InvalidRefreshTokenException;
import br.vivamais.saude.modules.auth.service.SessionService.OpenedSession;
import br.vivamais.saude.modules.auth.service.SessionService.Rotation;
import br.vivamais.saude.modules.privacy.entity.AuditAction;
import br.vivamais.saude.modules.privacy.entity.AuditOutcome;
import br.vivamais.saude.modules.privacy.service.AuditService;
import br.vivamais.saude.modules.privacy.service.AuditService.AuditEntry;
import br.vivamais.saude.shared.config.AppProperties;
import br.vivamais.saude.shared.exception.ApiException;
import br.vivamais.saude.shared.exception.Exceptions.ConflictException;
import br.vivamais.saude.shared.exception.Exceptions.NotFoundException;
import br.vivamais.saude.shared.security.CurrentUser;
import br.vivamais.saude.shared.security.JwtTokenService;
import br.vivamais.saude.shared.security.JwtTokenService.IssuedToken;
import br.vivamais.saude.shared.security.OpaqueTokens;
import br.vivamais.saude.shared.validation.Cpfs;
import br.vivamais.saude.shared.validation.Phone;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** Cadastro, login, renovação de sessão e logout. */
@Service
public class AuthService {

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenService tokens;
    private final SessionService sessions;
    private final UserMapper mapper;
    private final AuditService audit;
    private final Clock clock;
    private final AppProperties.Login loginPolicy;
    /**
     * Hash de referência com o mesmo custo dos hashes reais: comparar a senha mesmo quando o e-mail
     * não existe evita revelar contas pelo tempo de resposta.
     */
    private final String timingGuardHash;

    public AuthService(UserRepository users, PasswordEncoder passwordEncoder, JwtTokenService tokens,
                       SessionService sessions, UserMapper mapper, AuditService audit, Clock clock,
                       AppProperties props) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.tokens = tokens;
        this.sessions = sessions;
        this.mapper = mapper;
        this.audit = audit;
        this.clock = clock;
        this.loginPolicy = props.security().login();
        this.timingGuardHash = passwordEncoder.encode(OpaqueTokens.generate());
    }

    // ---- cadastro ---------------------------------------------------------------------------

    /** Cadastro público: sempre cria PACIENTE. O perfil nunca vem do cliente. */
    @Transactional
    public UserResponse register(RegisterRequest request, String clientIp) {
        String email = User.normalizeEmail(request.email());
        String cpf = Cpfs.normalize(request.cpf());
        if (users.existsByEmailIgnoreCase(email) || users.existsByCpf(cpf)) {
            audit.record(AuditEntry.of(AuditAction.REGISTER, AuditOutcome.FAILURE).ip(clientIp)
                    .detail("reason", "DUPLICATE"));
            // Mesma mensagem para e-mail ou CPF: não revela qual dos dois já existe.
            throw new ConflictException("REGISTRATION_CONFLICT",
                    "Não foi possível concluir o cadastro com estes dados. Se você já tem conta, use \"Esqueci minha senha\".");
        }
        Instant now = clock.instant();
        User user = new User(email, "", request.fullName().trim(), Role.PACIENTE);
        user.changePassword(passwordEncoder.encode(request.password()), now);
        user.setPersonalData(cpf, Phone.Validator.normalize(request.phone()), request.birthDate());
        user.acceptTerms(now);
        users.save(user);
        audit.recordAfterCommit(AuditEntry.of(AuditAction.REGISTER, AuditOutcome.SUCCESS)
                .actor(user.getId(), Role.PACIENTE.name()).subject(user.getId()).ip(clientIp));
        return mapper.toResponse(user);
    }

    // ---- login ------------------------------------------------------------------------------

    /**
     * Login por e-mail e senha. Mesma resposta para e-mail inexistente, senha errada, conta inativa ou
     * bloqueada. Após {@code max-failed-attempts} erros seguidos, a conta fica bloqueada por {@code lock-duration}.
     * <p>{@code noRollbackFor}: a contagem de tentativas erradas precisa ser gravada mesmo com a exceção.</p>
     */
    @Transactional(noRollbackFor = InvalidCredentialsException.class)
    public AuthResult login(LoginRequest request, String clientIp) {
        Instant now = clock.instant();
        Optional<User> found = users.findByEmailIgnoreCase(request.email().trim());
        String hash = found.map(User::getPasswordHash).orElse(timingGuardHash);
        boolean passwordOk = passwordEncoder.matches(request.password(), hash);

        if (found.isEmpty()) {
            audit.record(AuditEntry.of(AuditAction.LOGIN, AuditOutcome.FAILURE).ip(clientIp));
            throw new InvalidCredentialsException();
        }
        User user = found.get();
        if (!user.isActive() || user.isLocked(now) || !passwordOk) {
            String reason = !user.isActive() ? "INACTIVE" : user.isLocked(now) ? "LOCKED" : "BAD_PASSWORD";
            if (!passwordOk && user.isActive() && !user.isLocked(now)) {
                users.registerFailedLogin(user.getId(), loginPolicy.maxFailedAttempts(),
                        now.plus(loginPolicy.lockDuration()));
            }
            audit.record(AuditEntry.of(AuditAction.LOGIN, AuditOutcome.FAILURE)
                    .subject(user.getId()).ip(clientIp).detail("reason", reason));
            throw new InvalidCredentialsException();
        }

        if (passwordEncoder.upgradeEncoding(user.getPasswordHash())) {
            user.upgradePasswordHash(passwordEncoder.encode(request.password()));
        }
        user.recordSuccessfulLogin(now);
        OpenedSession session = sessions.open(user.getId(), clientIp);
        audit.record(AuditEntry.of(AuditAction.LOGIN, AuditOutcome.SUCCESS)
                .actor(user.getId(), user.getRole().name()).subject(user.getId()).ip(clientIp));
        return issue(user, session);
    }

    // ---- renovação --------------------------------------------------------------------------

    /** Troca o refresh token (do cookie) por um novo par access + refresh. */
    @Transactional(noRollbackFor = InvalidRefreshTokenException.class)
    public AuthResult refresh(String rawRefreshToken, String clientIp) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank() || rawRefreshToken.length() > 128) {
            throw new InvalidRefreshTokenException();
        }
        Rotation rotation = sessions.rotate(rawRefreshToken);
        if (!rotation.succeeded()) {
            if (rotation.reuseDetected()) {
                audit.record(AuditEntry.of(AuditAction.REFRESH_TOKEN_REUSE, AuditOutcome.DENIED)
                        .subject(rotation.userId()).resource("SESSION", rotation.sessionId().toString()).ip(clientIp));
            }
            throw new InvalidRefreshTokenException();
        }
        User user = users.findById(rotation.userId()).filter(User::isActive)
                .orElseThrow(InvalidRefreshTokenException::new);
        return issue(user, rotation.next());
    }

    // ---- logout -----------------------------------------------------------------------------

    /**
     * Encerra a sessão atual: a do access token, se houver; senão, a do cookie de refresh.
     * O access token deixa de valer na hora (a sessão dele é conferida a cada requisição).
     */
    @Transactional
    public void logout(CurrentUser user, String rawRefreshToken, String clientIp) {
        Optional<UUID> sessionId = Optional.ofNullable(user).map(CurrentUser::sessionId);
        if (sessionId.isEmpty() && rawRefreshToken != null && !rawRefreshToken.isBlank() && rawRefreshToken.length() <= 128) {
            sessionId = sessions.sessionOf(rawRefreshToken);
        }
        sessionId.flatMap(id -> sessions.revoke(id, SessionRevocationReason.LOGOUT)).ifPresent(s ->
                audit.record(AuditEntry.of(AuditAction.LOGOUT, AuditOutcome.SUCCESS)
                        .actor(s.getUserId(), user == null || user.role() == null ? null : user.role().name())
                        .subject(s.getUserId()).ip(clientIp)));
    }

    /** Encerra todas as sessões do usuário, em todos os dispositivos. */
    @Transactional
    public int logoutAll(CurrentUser user, String clientIp) {
        int revoked = sessions.revokeAll(user.id(), SessionRevocationReason.LOGOUT_ALL, null);
        audit.record(AuditEntry.of(AuditAction.LOGOUT_ALL, AuditOutcome.SUCCESS)
                .actor(user.id(), user.role().name()).subject(user.id()).ip(clientIp).detail("sessions", revoked));
        return revoked;
    }

    @Transactional(readOnly = true)
    public UserResponse me(UUID userId) {
        return users.findById(userId).filter(User::isActive).map(mapper::toResponse)
                .orElseThrow(() -> new NotFoundException("Usuário"));
    }

    private AuthResult issue(User user, OpenedSession session) {
        IssuedToken access = tokens.issue(user.getId(), user.getRole().name(), user.getFullName(), session.sessionId());
        TokenResponse body = new TokenResponse(access.value(), "Bearer", access.expiresInSeconds(), mapper.toResponse(user));
        return new AuthResult(body, session.refreshToken(), session.refreshExpiresAt());
    }

    /** Corpo da resposta + refresh token (que vai só para o cookie HttpOnly). */
    public record AuthResult(TokenResponse body, String refreshToken, Instant refreshExpiresAt) {
        @Override
        public String toString() {
            return "AuthResult[***]";
        }
    }

    public static class InvalidCredentialsException extends ApiException {
        public InvalidCredentialsException() {
            super(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "E-mail ou senha incorretos.");
        }
    }
}
