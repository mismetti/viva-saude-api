package br.vivamais.saude.modules.patient.controller;

import br.vivamais.saude.modules.patient.dto.PatientDtos.AuthorizedPatientResponse;
import br.vivamais.saude.modules.patient.dto.PatientDtos.PatientSummaryResponse;
import br.vivamais.saude.modules.patient.dto.PatientProfileDtos.PatientProfileResponse;
import br.vivamais.saude.modules.patient.dto.PatientProfileDtos.UpdatePatientProfileRequest;
import br.vivamais.saude.modules.patient.service.PatientProfileService;
import br.vivamais.saude.modules.patient.service.PatientService;
import br.vivamais.saude.shared.api.ApiResponse;
import br.vivamais.saude.shared.config.OpenApiConfig;
import br.vivamais.saude.shared.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/patients")
@Tag(name = "Pacientes", description = """
        Dados de pacientes. O id na rota indica só qual paciente se quer ver: a permissão é sempre decidida no \
        servidor a partir do token (paciente → só ele mesmo; profissional → só com autorização de atendimento \
        ativa; gestor e admin → nunca).""")
@SecurityRequirement(name = OpenApiConfig.BEARER)
public class PatientController {

    private final PatientService service;
    private final PatientProfileService profiles;

    public PatientController(PatientService service, PatientProfileService profiles) {
        this.service = service;
        this.profiles = profiles;
    }

    @GetMapping("/me/summary")
    @PreAuthorize("hasAuthority('PATIENT_DATA_SELF')")
    @Operation(summary = "Meu resumo (paciente)", description = "Usa o id do token; não recebe id do cliente.")
    public ApiResponse<PatientSummaryResponse> mySummary(@AuthenticationPrincipal Jwt jwt) {
        CurrentUser user = CurrentUser.from(jwt);
        return ApiResponse.ok(service.summary(user, user.id()));
    }

    @GetMapping("/{patientId}/summary")
    @PreAuthorize("hasAnyAuthority('PATIENT_DATA_SELF', 'PATIENT_DATA_AUTHORIZED')")
    @Operation(summary = "Resumo de um paciente", description = """
            PACIENTE: só o próprio id. PROFISSIONAL_SAUDE: só pacientes com autorização ativa. Qualquer outro \
            caso → 403 PATIENT_ACCESS_DENIED (mesma resposta exista ou não o paciente), e a tentativa é auditada.""")
    public ApiResponse<PatientSummaryResponse> summary(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID patientId) {
        return ApiResponse.ok(service.summary(CurrentUser.from(jwt), patientId));
    }

    @GetMapping("/{patient}/profile")
    @PreAuthorize("hasAnyAuthority('PATIENT_DATA_SELF', 'PATIENT_DATA_AUTHORIZED')")
    @Operation(summary = "Cadastro do paciente", description = "Use \"me\" para o próprio cadastro. Profissional: só com autorização ativa.")
    public ApiResponse<PatientProfileResponse> profile(@AuthenticationPrincipal Jwt jwt, @PathVariable PatientRef patient) {
        CurrentUser user = CurrentUser.from(jwt);
        return ApiResponse.ok(profiles.get(user, patient.resolve(user)));
    }

    @PutMapping("/me/profile")
    @PreAuthorize("hasAuthority('PATIENT_DATA_SELF')")
    @Operation(summary = "Atualizar meu cadastro (paciente)")
    public ApiResponse<PatientProfileResponse> updateProfile(@AuthenticationPrincipal Jwt jwt,
                                                             @Valid @RequestBody UpdatePatientProfileRequest request) {
        return ApiResponse.ok(profiles.updateOwn(CurrentUser.from(jwt), request));
    }

    @GetMapping
    @PreAuthorize("hasAuthority('PATIENT_DATA_AUTHORIZED')")
    @Operation(summary = "Meus pacientes autorizados (profissional)")
    public ApiResponse<List<AuthorizedPatientResponse>> authorized(@AuthenticationPrincipal Jwt jwt) {
        return ApiResponse.ok(service.authorizedPatients(CurrentUser.from(jwt)));
    }
}
