package br.vivamais.saude.modules.patient.controller;

import br.vivamais.saude.modules.patient.dto.PatientDtos.CareAccessGrantResponse;
import br.vivamais.saude.modules.patient.dto.PatientDtos.GrantCareAccessRequest;
import br.vivamais.saude.modules.patient.service.CareAccessService;
import br.vivamais.saude.shared.api.ApiResponse;
import br.vivamais.saude.shared.config.OpenApiConfig;
import br.vivamais.saude.shared.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/care-access")
@Tag(name = "Autorizações de atendimento", description = "Quais profissionais podem acessar dados de quais pacientes")
@SecurityRequirement(name = OpenApiConfig.BEARER)
public class CareAccessController {

    private final CareAccessService service;

    public CareAccessController(CareAccessService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('CARE_ACCESS_MANAGE')")
    @Operation(summary = "Conceder acesso (ADMIN)", description = "Paciente e profissional precisam estar ativos e com o perfil certo.")
    public ApiResponse<CareAccessGrantResponse> grant(@AuthenticationPrincipal Jwt jwt,
                                                      @Valid @RequestBody GrantCareAccessRequest request) {
        return ApiResponse.ok(service.grant(CurrentUser.from(jwt), request));
    }

    @DeleteMapping("/{grantId}")
    @PreAuthorize("hasAnyAuthority('CARE_ACCESS_MANAGE', 'PATIENT_DATA_SELF')")
    @Operation(summary = "Revogar acesso", description = "ADMIN revoga qualquer uma; o paciente, só as autorizações sobre ele (as demais respondem 404).")
    public ApiResponse<CareAccessGrantResponse> revoke(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID grantId) {
        return ApiResponse.ok(service.revoke(CurrentUser.from(jwt), grantId));
    }

    @GetMapping("/me")
    @PreAuthorize("hasAnyAuthority('PATIENT_DATA_SELF', 'PATIENT_DATA_AUTHORIZED')")
    @Operation(summary = "Minhas autorizações", description = "Paciente: quem pode ver meus dados (histórico). Profissional: autorizações ativas que recebi.")
    public ApiResponse<List<CareAccessGrantResponse>> mine(@AuthenticationPrincipal Jwt jwt) {
        return ApiResponse.ok(service.mine(CurrentUser.from(jwt)));
    }
}
