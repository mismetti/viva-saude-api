package br.vivamais.saude.modules.auth.dto;

import br.vivamais.saude.modules.auth.entity.Permission;
import br.vivamais.saude.modules.auth.entity.Role;
import br.vivamais.saude.shared.validation.Cpf;
import br.vivamais.saude.shared.validation.Phone;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;

/** DTOs de usuário e perfil. Nenhum expõe hash de senha, e o CPF sai sempre mascarado. */
public final class UserDtos {

    private UserDtos() {
    }

    @Schema(description = "Usuário autenticado (resumo usado pelo frontend para montar o menu)")
    public record UserResponse(UUID id, String email, String fullName, Role role, Set<Permission> permissions) {
    }

    @Schema(description = "Perfil completo do próprio usuário")
    public record ProfileResponse(
            UUID id,
            String fullName,
            String email,
            @Schema(description = "CPF mascarado", example = "***.982.247-**") String cpf,
            @Schema(example = "81988887777") String phone,
            LocalDate birthDate,
            Role role,
            Set<Permission> permissions,
            Instant createdAt,
            Instant lastLoginAt) {
    }

    @Schema(description = "Dados pessoais editáveis. E-mail e CPF não mudam por aqui.")
    public record UpdateProfileRequest(
            @NotBlank(message = "Informe o nome completo.") @Size(min = 3, max = 160, message = "O nome deve ter de 3 a 160 caracteres.")
            @Schema(example = "Marina Alves") String fullName,
            @Phone @Schema(example = "(81) 98888-7777") String phone,
            @Past(message = "A data de nascimento deve estar no passado.") LocalDate birthDate) {
    }

    @Schema(description = "Usuário na visão administrativa (sem dados de saúde)")
    public record AdminUserResponse(
            UUID id,
            String fullName,
            String email,
            @Schema(example = "***.982.247-**") String cpf,
            Role role,
            boolean active,
            @Schema(description = "Bloqueado temporariamente por tentativas de login erradas") boolean locked,
            Instant createdAt,
            Instant lastLoginAt) {
    }

    @Schema(description = """
            Criação de usuário por ADMIN. Não há campo de senha: a pessoa recebe um convite \
            (simulado nesta etapa) e define a própria senha.""")
    public record CreateUserRequest(
            @NotBlank(message = "Informe o nome completo.") @Size(min = 3, max = 160) String fullName,
            @NotBlank(message = "Informe o e-mail.") @Email(regexp = AuthDtos.EMAIL_REGEX, message = "E-mail inválido.")
            @Size(max = 160) String email,
            @NotBlank(message = "Informe o CPF.") @Cpf String cpf,
            @NotNull(message = "Informe o perfil.") Role role,
            @Phone String phone,
            @Past(message = "A data de nascimento deve estar no passado.") LocalDate birthDate) {
    }

    public record ChangeRoleRequest(@NotNull(message = "Informe o perfil.") Role role) {
    }

    public record ChangeStatusRequest(@NotNull(message = "Informe se a conta fica ativa.") Boolean active) {
    }

    @Schema(description = "Configurações de segurança vigentes (somente leitura; nenhum segredo)")
    public record SecuritySettingsResponse(
            long accessTokenTtlSeconds,
            long refreshTokenTtlSeconds,
            long sessionMaxAgeSeconds,
            int loginMaxFailedAttempts,
            long loginLockSeconds,
            long passwordResetTtlSeconds,
            long invitationTtlSeconds,
            boolean simulatedMailbox,
            int privacyMinGroupSize) {
    }
}
