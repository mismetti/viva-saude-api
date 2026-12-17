package br.vivamais.saude.modules.healthrecord.controller;

import br.vivamais.saude.modules.healthrecord.dto.CategoryDetails.AllergyDetails;
import br.vivamais.saude.modules.healthrecord.dto.HealthRecordDtos.HealthRecordResponse;
import br.vivamais.saude.modules.healthrecord.dto.HealthRecordDtos.HistoryPage;
import br.vivamais.saude.modules.healthrecord.dto.HealthRecordDtos.RecordFilter;
import br.vivamais.saude.modules.healthrecord.entity.AllergenType;
import br.vivamais.saude.modules.healthrecord.entity.Allergy;
import br.vivamais.saude.modules.healthrecord.entity.AllergySeverity;
import br.vivamais.saude.modules.healthrecord.service.AllergyService;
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
@RequestMapping("/api/v1/patients/{patient}/allergies")
@Tag(name = "Prontuário: alergias", description = "Alergias")
@SecurityRequirement(name = OpenApiConfig.BEARER)
public class AllergyController extends WritableCategoryController<Allergy, AllergyDetails> {

    private final AllergyService service;

    public AllergyController(AllergyService service) {
        super(service);
        this.service = service;
    }

    @GetMapping
    @PreAuthorize(CAN_ACCESS)
    @Operation(summary = "Listar", description = "Do evento mais recente para o mais antigo. Lista vazia não significa ausência de alergias.")
    public ApiResponse<HistoryPage<HealthRecordResponse<AllergyDetails>>> list(
            @AuthenticationPrincipal Jwt jwt, @PathVariable PatientRef patient,
            @Valid @ParameterObject RecordFilter filter,
            @RequestParam(required = false) AllergenType allergenType,
            @RequestParam(required = false) AllergySeverity severity,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        CurrentUser user = CurrentUser.from(jwt);
        return ApiResponse.ok(service.list(user, patient.resolve(user), filter, allergenType, severity, page, size));
    }
}
