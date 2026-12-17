package br.vivamais.saude.modules.healthrecord.controller;

import br.vivamais.saude.modules.healthrecord.dto.CategoryDetails.VaccinationDetails;
import br.vivamais.saude.modules.healthrecord.dto.HealthRecordDtos.HealthRecordResponse;
import br.vivamais.saude.modules.healthrecord.dto.HealthRecordDtos.HistoryPage;
import br.vivamais.saude.modules.healthrecord.dto.HealthRecordDtos.RecordFilter;
import br.vivamais.saude.modules.healthrecord.entity.VaccinationRecord;
import br.vivamais.saude.modules.healthrecord.service.VaccinationService;
import br.vivamais.saude.modules.patient.controller.PatientRef;
import br.vivamais.saude.shared.api.ApiResponse;
import br.vivamais.saude.shared.config.OpenApiConfig;
import br.vivamais.saude.shared.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/patients/{patient}/vaccinations")
@Tag(name = "Prontuário: vacinas", description = "Vacinas recebidas. Ausência de registro não significa ausência de vacinação")
@SecurityRequirement(name = OpenApiConfig.BEARER)
public class VaccinationController extends WritableCategoryController<VaccinationRecord, VaccinationDetails> {

    private final VaccinationService service;

    public VaccinationController(VaccinationService service) {
        super(service);
        this.service = service;
    }

    @GetMapping
    @PreAuthorize(CAN_ACCESS)
    @Operation(summary = "Listar", description = "Do evento mais recente para o mais antigo. Exiba sempre o campo notice.")
    public ApiResponse<HistoryPage<HealthRecordResponse<VaccinationDetails>>> list(
            @AuthenticationPrincipal Jwt jwt, @PathVariable PatientRef patient,
            @Valid @ParameterObject RecordFilter filter,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        CurrentUser user = CurrentUser.from(jwt);
        return ApiResponse.ok(service.list(user, patient.resolve(user), filter, page, size));
    }
}
