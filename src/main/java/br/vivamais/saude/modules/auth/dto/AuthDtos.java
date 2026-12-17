package br.vivamais.saude.modules.auth.dto;

import br.vivamais.saude.modules.auth.dto.UserDtos.UserResponse;
import br.vivamais.saude.shared.validation.Cpf;
import br.vivamais.saude.shared.validation.Phone;
import br.vivamais.saude.shared.validation.StrongPassword;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/**
 * DTOs do módulo de autenticação. Entidades nunca saem dos controllers.
 * Todo DTO com senha ou token sobrescreve {@code toString()} para nunca aparecer em log.
 */
public final class AuthDtos {

    /** Exige domínio com ponto (o {@code @Email} padrão aceita "a@b"). */
    public static final String EMAIL_REGEX = "^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$";

    private AuthDtos() {
    }

    @Schema(description = "Credenciais de acesso")
    public record LoginRequest(
            @NotBlank(message = "Informe o e-mail.") @Email(message = "E-mail inválido.") @Size(max = 160)
            @Schema(example = "marina.alves@exemplo.com") String email,
            @NotBlank(message = "Informe a senha.") @Size(max = 128)
            @Schema(example = "Demo@12345") String password) {

        @Override
        public String toString() {
            return "LoginRequest[password=***]";
        }
    }

    @Schema(description = """
            Cadastro público. Sempre cria uma conta de PACIENTE: qualquer campo de perfil enviado é ignorado. \
            Profissionais, gestores e administradores são criados por um ADMIN.""")
    public record RegisterRequest(
            @NotBlank(message = "Informe o nome completo.") @Size(min = 3, max = 160, message = "O nome deve ter de 3 a 160 caracteres.")
            @Schema(example = "Lucas Martins") String fullName,
            @NotBlank(message = "Informe o e-mail.") @Email(regexp = EMAIL_REGEX, message = "E-mail inválido.")
            @Size(max = 160, message = "E-mail muito longo.")
            @Schema(example = "lucas.martins@exemplo.com") String email,
            @NotBlank(message = "Informe o CPF.") @Cpf
            @Schema(example = "529.982.247-25", description = "Com ou sem pontuação") String cpf,
            @NotBlank(message = "Informe a senha.") @StrongPassword
            @Schema(example = "Senha@2026") String password,
            @Phone @Schema(example = "(81) 98888-7777") String phone,
            @Past(message = "A data de nascimento deve estar no passado.")
            @Schema(example = "1990-05-20") LocalDate birthDate,
            @AssertTrue(message = "É preciso aceitar o aviso de privacidade.")
            @Schema(description = "Aceite do aviso de privacidade (LGPD)", example = "true") boolean acceptTerms) {

        @Override
        public String toString() {
            return "RegisterRequest[password=***]";
        }
    }

    @Schema(description = """
            Access token (JWT) de curta duração. O refresh token NÃO vem no corpo: ele é enviado no cookie \
            HttpOnly `vs_refresh` (Path=/api/v1/auth, SameSite=Strict), inacessível ao JavaScript.""")
    public record TokenResponse(
            String accessToken,
            @Schema(example = "Bearer") String tokenType,
            @Schema(description = "Validade do access token, em segundos", example = "900") long expiresIn,
            UserResponse user) {

        @Override
        public String toString() {
            return "TokenResponse[accessToken=***, user=" + (user == null ? null : user.id()) + "]";
        }
    }

    public record ForgotPasswordRequest(
            @NotBlank(message = "Informe o e-mail.") @Email(message = "E-mail inválido.") @Size(max = 160)
            @Schema(example = "marina.alves@exemplo.com") String email) {

        @Override
        public String toString() {
            return "ForgotPasswordRequest[email=***]";
        }
    }

    public record ResetPasswordRequest(
            @NotBlank(message = "Informe o código de redefinição.") @Size(max = 128) String token,
            @NotBlank(message = "Informe a nova senha.") @StrongPassword
            @Schema(example = "NovaSenha@2026") String newPassword) {

        @Override
        public String toString() {
            return "ResetPasswordRequest[token=***, newPassword=***]";
        }
    }

    public record ChangePasswordRequest(
            @NotBlank(message = "Informe a senha atual.") @Size(max = 128) String currentPassword,
            @NotBlank(message = "Informe a nova senha.") @StrongPassword String newPassword) {

        @Override
        public String toString() {
            return "ChangePasswordRequest[***]";
        }
    }

    public record MessageResponse(String message) {
    }
}
