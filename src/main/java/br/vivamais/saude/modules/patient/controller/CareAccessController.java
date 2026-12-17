package br.vivamais.saude.modules.patient.controller;

import br.vivamais.saude.modules.patient.dto.PatientDtos.CareAccessGrantResponse;
import br.vivamais.saude.modules.patient.dto.PatientDtos.GrantCareAccessRequest;
import br.vivamais.saude.modules.patient.dto.PatientDtos.CareTeamPatientResponse;
import br.vivamais.saude.modules.patient.dto.PatientDtos.ProfessionalOptionResponse;
import br.vivamais.saude.modules.patient.dto.PatientDtos.TransferCareRequest;
import br.vivamais.saude.modules.patient.dto.PatientDtos.TransferCareResponse;
import br.vivamais.saude.modules.patient.service.CareAccessService;
import br.vivamais.saude.modules.patient.service.CareTeamService;
import br.vivamais.saude.modules.patient.service.PatientRegistrationService;
import br.vivamais.saude.modules.patient.dto.PatientProfileDtos.PatientRegistrationResponse;
import br.vivamais.saude.modules.patient.dto.PatientProfileDtos.UpdatePatientRegistrationRequest;
import br.vivamais.saude.shared.api.PageResponse;
import br.vivamais.saude.shared.api.ApiResponse;
import br.vivamais.saude.shared.config.OpenApiConfig;
import br.vivamais.saude.shared.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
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
    private final CareTeamService team;
    private final PatientRegistrationService registrations;

    public CareAccessController(CareAccessService service, CareTeamService team, PatientRegistrationService registrations) {
        this.service = service;
        this.team = team;
        this.registrations = registrations;
    }

    @GetMapping("/patients")
    @PreAuthorize("hasAuthority('CARE_ACCESS_MANAGE')")
    @Operation(summary = "Pacientes ativos e quem os atende (GESTOR ou ADMIN)",
            description = "Busca opcional por nome ou e-mail. Traz só nome e idade do paciente; nenhum CPF ou dado de saúde.")
    public ApiResponse<PageResponse<CareTeamPatientResponse>> patients(
            @RequestParam(required = false) @Size(max = 100) String search,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return ApiResponse.ok(team.patients(search, page, size));
    }

    @GetMapping("/professionals")
    @PreAuthorize("hasAuthority('CARE_ACCESS_MANAGE')")
    @Operation(summary = "Profissionais de saúde ativos (GESTOR ou ADMIN)", description = "Com o número de pacientes que cada um atende hoje.")
    public ApiResponse<List<ProfessionalOptionResponse>> professionals() {
        return ApiResponse.ok(team.professionals());
    }

    @GetMapping("/patients/{patientId}/registration")
    @PreAuthorize("hasAuthority('PATIENT_REGISTRATION_MANAGE')")
    @Operation(summary = "Dados de contato do paciente (GESTOR)", description = """
            Telefone, endereço, contato de emergência e unidade de referência. Sem CPF, CNS, e-mail ou dado de saúde. \
            A leitura fica na auditoria e aparece para o paciente.""")
    public ApiResponse<PatientRegistrationResponse> registration(@AuthenticationPrincipal Jwt jwt,
                                                                 @PathVariable UUID patientId) {
        return ApiResponse.ok(registrations.get(CurrentUser.from(jwt), patientId));
    }

    @PutMapping("/patients/{patientId}/registration")
    @PreAuthorize("hasAuthority('PATIENT_REGISTRATION_MANAGE')")
    @Operation(summary = "Atualizar dados de contato do paciente (GESTOR)", description = """
            Substitui telefone, endereço, contato de emergência e unidade de referência. Exige motivo, que fica na \
            auditoria com os nomes dos campos alterados (os valores não). Envie em expectedUpdatedAt o updatedAt lido: \
            se o cadastro mudou nesse meio-tempo, responde 409 REGISTRATION_CHANGED.""")
    public ApiResponse<PatientRegistrationResponse> updateRegistration(@AuthenticationPrincipal Jwt jwt,
                                                                       @PathVariable UUID patientId,
                                                                       @Valid @RequestBody UpdatePatientRegistrationRequest request) {
        return ApiResponse.ok(registrations.update(CurrentUser.from(jwt), patientId, request));
    }

    @PostMapping("/transfers")
    @PreAuthorize("hasAuthority('CARE_ACCESS_MANAGE')")
    @Operation(summary = "Transferir paciente para outro profissional (GESTOR ou ADMIN)", description = """
            Encerra a autorização do profissional de origem (se informado) e abre uma para o de destino, \
            numa única operação. As duas mudanças aparecem para o paciente em quem acessou seus dados.""")
    public ApiResponse<TransferCareResponse> transfer(@AuthenticationPrincipal Jwt jwt,
                                                      @Valid @RequestBody TransferCareRequest request) {
        return ApiResponse.ok(team.transfer(CurrentUser.from(jwt), request));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('CARE_ACCESS_MANAGE')")
    @Operation(summary = "Conceder acesso (GESTOR ou ADMIN)", description = "Paciente e profissional precisam estar ativos e com o perfil certo.")
    public ApiResponse<CareAccessGrantResponse> grant(@AuthenticationPrincipal Jwt jwt,
                                                      @Valid @RequestBody GrantCareAccessRequest request) {
        return ApiResponse.ok(service.grant(CurrentUser.from(jwt), request));
    }

    @DeleteMapping("/{grantId}")
    @PreAuthorize("hasAnyAuthority('CARE_ACCESS_MANAGE', 'PATIENT_DATA_SELF')")
    @Operation(summary = "Revogar acesso", description = "GESTOR e ADMIN revogam qualquer uma; o paciente, só as autorizações sobre ele (as demais respondem 404).")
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
