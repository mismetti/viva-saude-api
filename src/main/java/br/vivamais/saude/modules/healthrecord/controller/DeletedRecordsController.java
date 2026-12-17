package br.vivamais.saude.modules.healthrecord.controller;

import br.vivamais.saude.modules.healthrecord.dto.HealthRecordDtos.DeletedRecordResponse;
import br.vivamais.saude.modules.healthrecord.dto.HealthRecordDtos.HistoryPage;
import br.vivamais.saude.modules.healthrecord.service.HealthHistoryService;
import br.vivamais.saude.shared.api.ApiResponse;
import br.vivamais.saude.shared.config.OpenApiConfig;
import br.vivamais.saude.shared.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Prontuário: histórico completo")
@SecurityRequirement(name = OpenApiConfig.BEARER)
public class DeletedRecordsController {

    private final HealthHistoryService service;

    public DeletedRecordsController(HealthHistoryService service) {
        this.service = service;
    }

    @GetMapping("/api/v1/patients/me/deleted-health-records")
    @PreAuthorize("hasAuthority('PATIENT_DATA_SELF')")
    @Operation(summary = "Meus registros excluídos (paciente)", description = "Quem excluiu, quando e por quê.")
    public ApiResponse<HistoryPage<DeletedRecordResponse>> deleted(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return ApiResponse.ok(service.deleted(CurrentUser.from(jwt), page, size));
    }
}
