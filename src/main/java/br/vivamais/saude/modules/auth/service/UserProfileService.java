package br.vivamais.saude.modules.auth.service;

import br.vivamais.saude.modules.auth.dto.UserDtos.ProfileResponse;
import br.vivamais.saude.modules.auth.dto.UserDtos.UpdateProfileRequest;
import br.vivamais.saude.modules.auth.entity.User;
import br.vivamais.saude.modules.auth.mapper.UserMapper;
import br.vivamais.saude.modules.auth.repository.UserRepository;
import br.vivamais.saude.modules.privacy.entity.AuditAction;
import br.vivamais.saude.modules.privacy.entity.AuditOutcome;
import br.vivamais.saude.modules.privacy.service.AuditService;
import br.vivamais.saude.modules.privacy.service.AuditService.AuditEntry;
import br.vivamais.saude.shared.exception.Exceptions.NotFoundException;
import br.vivamais.saude.shared.security.CurrentUser;
import br.vivamais.saude.shared.validation.Phone;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Perfil do próprio usuário. O id vem sempre do token, nunca da requisição. */
@Service
public class UserProfileService {

    private final UserRepository users;
    private final UserMapper mapper;
    private final AuditService audit;

    public UserProfileService(UserRepository users, UserMapper mapper, AuditService audit) {
        this.users = users;
        this.mapper = mapper;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public ProfileResponse get(CurrentUser current) {
        return mapper.toProfile(load(current));
    }

    @Transactional
    public ProfileResponse update(CurrentUser current, UpdateProfileRequest request, String clientIp) {
        User user = load(current);
        user.updatePersonalData(request.fullName().trim(), Phone.Validator.normalize(request.phone()), request.birthDate());
        audit.record(AuditEntry.of(AuditAction.PROFILE_UPDATED, AuditOutcome.SUCCESS)
                .actor(user.getId(), user.getRole().name()).subject(user.getId()).ip(clientIp));
        return mapper.toProfile(user);
    }

    private User load(CurrentUser current) {
        return users.findById(current.id()).filter(User::isActive)
                .orElseThrow(() -> new NotFoundException("Usuário"));
    }
}
