package br.vivamais.saude.modules.auth.controller;

import br.vivamais.saude.modules.auth.dto.AuthDtos.ChangePasswordRequest;
import br.vivamais.saude.modules.auth.dto.AuthDtos.MessageResponse;
import br.vivamais.saude.modules.auth.dto.UserDtos.ProfileResponse;
import br.vivamais.saude.modules.auth.dto.UserDtos.UpdateProfileRequest;
import br.vivamais.saude.modules.auth.service.PasswordService;
import br.vivamais.saude.modules.auth.service.UserProfileService;
import br.vivamais.saude.shared.api.ApiResponse;
import br.vivamais.saude.shared.config.OpenApiConfig;
import br.vivamais.saude.shared.security.ClientIp;
import br.vivamais.saude.shared.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Perfil do próprio usuário. Não há id na rota: o usuário é sempre o do token. */
@RestController
@RequestMapping("/api/v1/users/me")
@Tag(name = "Meu perfil", description = "Dados pessoais e senha do usuário autenticado (qualquer perfil)")
@SecurityRequirement(name = OpenApiConfig.BEARER)
public class UserController {

    private final UserProfileService profiles;
    private final PasswordService passwords;

    public UserController(UserProfileService profiles, PasswordService passwords) {
        this.profiles = profiles;
        this.passwords = passwords;
    }

    @GetMapping
    @Operation(summary = "Ver meu perfil", description = "CPF sempre mascarado.")
    public ApiResponse<ProfileResponse> get(@AuthenticationPrincipal Jwt jwt) {
        return ApiResponse.ok(profiles.get(CurrentUser.from(jwt)));
    }

    @PutMapping
    @Operation(summary = "Atualizar meus dados pessoais", description = "Nome, telefone e data de nascimento. E-mail, CPF e perfil não mudam por aqui.")
    public ApiResponse<ProfileResponse> update(@AuthenticationPrincipal Jwt jwt,
                                               @Valid @RequestBody UpdateProfileRequest request,
                                               HttpServletRequest http) {
        return ApiResponse.ok(profiles.update(CurrentUser.from(jwt), request, ClientIp.of(http)));
    }

    @PostMapping("/password")
    @Operation(summary = "Trocar minha senha", description = "Exige a senha atual. Mantém esta sessão e encerra as demais.")
    public ApiResponse<MessageResponse> changePassword(@AuthenticationPrincipal Jwt jwt,
                                                       @Valid @RequestBody ChangePasswordRequest request,
                                                       HttpServletRequest http) {
        passwords.change(CurrentUser.from(jwt), request, ClientIp.of(http));
        return ApiResponse.ok(new MessageResponse("Senha alterada. As outras sessões foram encerradas."));
    }
}
