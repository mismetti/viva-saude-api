package br.vivamais.saude.modules.auth.controller;

import br.vivamais.saude.modules.auth.dto.UserDtos.AdminUserResponse;
import br.vivamais.saude.modules.auth.dto.UserDtos.ChangeRoleRequest;
import br.vivamais.saude.modules.auth.dto.UserDtos.ChangeStatusRequest;
import br.vivamais.saude.modules.auth.dto.UserDtos.CreateUserRequest;
import br.vivamais.saude.modules.auth.dto.UserDtos.SecuritySettingsResponse;
import br.vivamais.saude.modules.auth.entity.Role;
import br.vivamais.saude.modules.auth.service.UserAdminService;
import br.vivamais.saude.shared.api.ApiResponse;
import br.vivamais.saude.shared.api.PageResponse;
import br.vivamais.saude.shared.config.OpenApiConfig;
import br.vivamais.saude.shared.security.ClientIp;
import br.vivamais.saude.shared.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin")
@Tag(name = "Administração", description = "Somente ADMIN. Gestão de contas e configurações; sem acesso a dados de saúde.")
@SecurityRequirement(name = OpenApiConfig.BEARER)
public class AdminUserController {

    private final UserAdminService service;

    public AdminUserController(UserAdminService service) {
        this.service = service;
    }

    @GetMapping("/users")
    @PreAuthorize("hasAuthority('USERS_MANAGE')")
    @Operation(summary = "Listar usuários", description = "Filtros opcionais: texto (nome ou e-mail), perfil e status.")
    public ApiResponse<PageResponse<AdminUserResponse>> list(
            @RequestParam(required = false) @Size(max = 100) String search,
            @RequestParam(required = false) Role role,
            @RequestParam(required = false) Boolean active,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return ApiResponse.ok(service.list(search, role, active, page, size));
    }

    @GetMapping("/users/{id}")
    @PreAuthorize("hasAuthority('USERS_MANAGE')")
    @Operation(summary = "Ver usuário")
    public ApiResponse<AdminUserResponse> get(@PathVariable UUID id) {
        return ApiResponse.ok(service.get(id));
    }

    @PostMapping("/users")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('USERS_MANAGE')")
    @Operation(summary = "Criar usuário (qualquer perfil)", description = """
            Cria a conta sem senha conhecida e envia um convite (simulado; no perfil local aparece em \
            GET /api/v1/dev/mailbox). A pessoa define a senha em POST /api/v1/auth/password/reset.""")
    public ApiResponse<AdminUserResponse> create(@AuthenticationPrincipal Jwt jwt,
                                                 @Valid @RequestBody CreateUserRequest request,
                                                 HttpServletRequest http) {
        return ApiResponse.ok(service.create(CurrentUser.from(jwt), request, ClientIp.of(http)));
    }

    @PatchMapping("/users/{id}/role")
    @PreAuthorize("hasAuthority('USERS_MANAGE')")
    @Operation(summary = "Mudar perfil", description = "Encerra as sessões da pessoa. Não é possível mudar o próprio perfil.")
    public ApiResponse<AdminUserResponse> changeRole(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
                                                     @Valid @RequestBody ChangeRoleRequest request,
                                                     HttpServletRequest http) {
        return ApiResponse.ok(service.changeRole(CurrentUser.from(jwt), id, request.role(), ClientIp.of(http)));
    }

    @PatchMapping("/users/{id}/status")
    @PreAuthorize("hasAuthority('USERS_MANAGE')")
    @Operation(summary = "Ativar ou desativar conta", description = "Desativar encerra todas as sessões na hora. Não vale para a própria conta.")
    public ApiResponse<AdminUserResponse> changeStatus(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
                                                       @Valid @RequestBody ChangeStatusRequest request,
                                                       HttpServletRequest http) {
        return ApiResponse.ok(service.changeStatus(CurrentUser.from(jwt), id, request.active(), ClientIp.of(http)));
    }

    @GetMapping("/settings")
    @PreAuthorize("hasAuthority('SETTINGS_READ')")
    @Operation(summary = "Configurações de segurança vigentes", description = "Somente leitura. Nenhum segredo é exibido.")
    public ApiResponse<SecuritySettingsResponse> settings() {
        return ApiResponse.ok(service.settings());
    }
}
