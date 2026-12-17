package br.vivamais.saude.modules.auth.mapper;

import br.vivamais.saude.modules.auth.dto.UserDtos.AdminUserResponse;
import br.vivamais.saude.modules.auth.dto.UserDtos.ProfileResponse;
import br.vivamais.saude.modules.auth.dto.UserDtos.UserResponse;
import br.vivamais.saude.modules.auth.entity.User;
import br.vivamais.saude.shared.validation.Cpfs;
import org.springframework.stereotype.Component;

import java.time.Instant;

/** Entidade → DTO. O hash da senha nunca é copiado; o CPF sai mascarado. */
@Component
public class UserMapper {

    public UserResponse toResponse(User user) {
        return new UserResponse(user.getId(), user.getEmail(), user.getFullName(), user.getRole(),
                user.getRole().permissions());
    }

    public ProfileResponse toProfile(User user) {
        return new ProfileResponse(user.getId(), user.getFullName(), user.getEmail(), Cpfs.mask(user.getCpf()),
                user.getPhone(), user.getBirthDate(), user.getRole(), user.getRole().permissions(),
                user.getCreatedAt(), user.getLastLoginAt());
    }

    public AdminUserResponse toAdmin(User user, Instant now) {
        return new AdminUserResponse(user.getId(), user.getFullName(), user.getEmail(), Cpfs.mask(user.getCpf()),
                user.getRole(), user.isActive(), user.isLocked(now), user.getCreatedAt(), user.getLastLoginAt());
    }
}
