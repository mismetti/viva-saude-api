package br.vivamais.saude.modules.auth.service;

import br.vivamais.saude.modules.auth.dto.UserDtos.AdminUserResponse;
import br.vivamais.saude.modules.auth.dto.UserDtos.CreateUserRequest;
import br.vivamais.saude.modules.auth.dto.UserDtos.SecuritySettingsResponse;
import br.vivamais.saude.modules.auth.entity.Role;
import br.vivamais.saude.modules.auth.entity.SessionRevocationReason;
import br.vivamais.saude.modules.auth.entity.User;
import br.vivamais.saude.modules.auth.mapper.UserMapper;
import br.vivamais.saude.modules.auth.repository.UserRepository;
import br.vivamais.saude.modules.privacy.entity.AuditAction;
import br.vivamais.saude.modules.privacy.entity.AuditOutcome;
import br.vivamais.saude.modules.privacy.service.AuditService;
import br.vivamais.saude.modules.privacy.service.AuditService.AuditEntry;
import br.vivamais.saude.shared.api.PageResponse;
import br.vivamais.saude.shared.config.AppProperties;
import br.vivamais.saude.shared.exception.Exceptions.BusinessRuleException;
import br.vivamais.saude.shared.exception.Exceptions.ConflictException;
import br.vivamais.saude.shared.exception.Exceptions.NotFoundException;
import br.vivamais.saude.shared.security.CurrentUser;
import br.vivamais.saude.shared.security.OpaqueTokens;
import br.vivamais.saude.shared.validation.Cpfs;
import br.vivamais.saude.shared.validation.Phone;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

/** Gestão de usuários pelo ADMIN. Não dá acesso a dados de saúde. */
@Service
public class UserAdminService {

    private final UserRepository users;
    private final UserMapper mapper;
    private final PasswordEncoder passwordEncoder;
    private final PasswordService passwords;
    private final SessionService sessions;
    private final AuditService audit;
    private final Clock clock;
    private final AppProperties props;

    public UserAdminService(UserRepository users, UserMapper mapper, PasswordEncoder passwordEncoder,
                            PasswordService passwords, SessionService sessions, AuditService audit, Clock clock,
                            AppProperties props) {
        this.users = users;
        this.mapper = mapper;
        this.passwordEncoder = passwordEncoder;
        this.passwords = passwords;
        this.sessions = sessions;
        this.audit = audit;
        this.clock = clock;
        this.props = props;
    }

    @Transactional(readOnly = true)
    public PageResponse<AdminUserResponse> list(String search, Role role, Boolean active, int page, int size) {
        String pattern = search == null || search.isBlank() ? null
                : "%" + search.trim().toLowerCase(Locale.ROOT).replace("%", "").replace("_", "") + "%";
        Instant now = clock.instant();
        return PageResponse.of(users.search(pattern, role, active,
                        PageRequest.of(page, size, Sort.by("fullName").ascending())),
                u -> mapper.toAdmin(u, now));
    }

    @Transactional(readOnly = true)
    public AdminUserResponse get(UUID id) {
        return mapper.toAdmin(find(id), clock.instant());
    }

    /** Cria a conta sem senha utilizável e envia um convite (simulado) para a pessoa definir a dela. */
    @Transactional
    public AdminUserResponse create(CurrentUser admin, CreateUserRequest request, String clientIp) {
        String email = User.normalizeEmail(request.email());
        String cpf = Cpfs.normalize(request.cpf());
        if (users.existsByEmailIgnoreCase(email) || users.existsByCpf(cpf)) {
            throw new ConflictException("USER_ALREADY_EXISTS", "Já existe uma conta com este e-mail ou CPF.");
        }
        // Senha aleatória descartada: ninguém a conhece; o acesso começa pelo convite.
        User user = new User(email, passwordEncoder.encode(OpaqueTokens.generate()), request.fullName().trim(),
                request.role());
        user.setPersonalData(cpf, Phone.Validator.normalize(request.phone()), request.birthDate());
        users.save(user);
        passwords.invite(user);
        audit.recordAfterCommit(AuditEntry.of(AuditAction.USER_CREATED, AuditOutcome.SUCCESS)
                .actor(admin.id(), admin.role().name()).subject(user.getId()).ip(clientIp)
                .detail("role", request.role().name()));
        return mapper.toAdmin(user, clock.instant());
    }

    /** Muda o perfil e encerra as sessões da pessoa, para que o novo perfil valha já no próximo token. */
    @Transactional
    public AdminUserResponse changeRole(CurrentUser admin, UUID id, Role role, String clientIp) {
        preventSelfChange(admin, id);
        User user = find(id);
        Role previous = user.getRole();
        if (previous != role) {
            user.changeRole(role);
            sessions.revokeAll(user.getId(), SessionRevocationReason.ROLE_CHANGED, null);
            audit.record(AuditEntry.of(AuditAction.USER_ROLE_CHANGED, AuditOutcome.SUCCESS)
                    .actor(admin.id(), admin.role().name()).subject(user.getId()).ip(clientIp)
                    .detail("from", previous.name()).detail("to", role.name()));
        }
        return mapper.toAdmin(user, clock.instant());
    }

    /** Ativa ou desativa. Desativar encerra todas as sessões na hora. */
    @Transactional
    public AdminUserResponse changeStatus(CurrentUser admin, UUID id, boolean active, String clientIp) {
        preventSelfChange(admin, id);
        User user = find(id);
        if (user.isActive() != active) {
            if (active) {
                user.activate();
            } else {
                user.deactivate();
                sessions.revokeAll(user.getId(), SessionRevocationReason.ACCOUNT_DEACTIVATED, null);
            }
            audit.record(AuditEntry.of(AuditAction.USER_STATUS_CHANGED, AuditOutcome.SUCCESS)
                    .actor(admin.id(), admin.role().name()).subject(user.getId()).ip(clientIp)
                    .detail("active", active));
        }
        return mapper.toAdmin(user, clock.instant());
    }

    public SecuritySettingsResponse settings() {
        AppProperties.Security s = props.security();
        return new SecuritySettingsResponse(
                s.jwt().ttl().toSeconds(),
                s.refresh().ttl().toSeconds(),
                s.refresh().sessionMaxAge().toSeconds(),
                s.login().maxFailedAttempts(),
                s.login().lockDuration().toSeconds(),
                s.password().resetTtl().toSeconds(),
                s.password().invitationTtl().toSeconds(),
                s.password().simulatedMailbox(),
                props.privacy().minGroupSize());
    }

    /** Evita que um ADMIN se tranque para fora (rebaixando ou desativando a própria conta). */
    private static void preventSelfChange(CurrentUser admin, UUID target) {
        if (admin.id().equals(target)) {
            throw new BusinessRuleException("SELF_CHANGE_NOT_ALLOWED",
                    "Você não pode alterar o perfil ou o status da sua própria conta.");
        }
    }

    private User find(UUID id) {
        return users.findById(id).orElseThrow(() -> new NotFoundException("Usuário"));
    }
}
