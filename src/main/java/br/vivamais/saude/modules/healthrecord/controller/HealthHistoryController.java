package br.vivamais.saude.modules.healthrecord.controller;

import br.vivamais.saude.modules.healthrecord.dto.HealthRecordDtos.DeletedRecordResponse;
import br.vivamais.saude.modules.healthrecord.dto.HealthRecordDtos.DeletionRequest;
import br.vivamais.saude.modules.healthrecord.dto.HealthRecordDtos.HistoryPage;
import br.vivamais.saude.modules.healthrecord.dto.HealthRecordDtos.RecordFilter;
import br.vivamais.saude.modules.healthrecord.dto.HealthRecordDtos.RecordHeader;
import br.vivamais.saude.modules.healthrecord.dto.HealthRecordDtos.RevisionResponse;
import br.vivamais.saude.modules.healthrecord.dto.HealthRecordDtos.TimelineItem;
import br.vivamais.saude.modules.healthrecord.dto.HealthRecordDtos.VerificationRequest;
import br.vivamais.saude.modules.healthrecord.entity.RecordCategory;
import br.vivamais.saude.modules.healthrecord.service.HealthHistoryService;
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
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/patients/{patient}/health-records")
@Tag(name = "Prontuário: histórico completo", description = "Linha do tempo com todas as categorias, verificação, exclusão e versões anteriores")
@SecurityRequirement(name = OpenApiConfig.BEARER)
public class HealthHistoryController {

    private final HealthHistoryService service;

    public HealthHistoryController(HealthHistoryService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize(CategoryController.CAN_ACCESS)
    @Operation(summary = "Histórico completo", description = """
            Todas as categorias, do evento mais recente para o mais antigo, com a origem de cada registro. Não traz laudos, \
            observações nem arquivos: use a consulta individual da categoria. O parâmetro category pode se repetir.""")
    public ApiResponse<HistoryPage<TimelineItem>> timeline(
            @AuthenticationPrincipal Jwt jwt, @PathVariable PatientRef patient,
            @RequestParam(required = false) List<RecordCategory> category,
            @Valid @ParameterObject RecordFilter filter,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        CurrentUser user = CurrentUser.from(jwt);
        return ApiResponse.ok(service.timeline(user, patient.resolve(user), category, filter, page, size));
    }

    @PostMapping("/{id}/deletion")
    @PreAuthorize(CategoryController.CAN_ACCESS)
    @Operation(summary = "Excluir um registro", description = """
            Vale para qualquer categoria. Só quem fez o registro exclui, informando o motivo. O registro sai de todas as \
            consultas, mas é guardado com autor, data e motivo.""")
    public ApiResponse<DeletedRecordResponse> delete(@AuthenticationPrincipal Jwt jwt, @PathVariable PatientRef patient,
                                                     @PathVariable UUID id, @Valid @RequestBody DeletionRequest request) {
        CurrentUser user = CurrentUser.from(jwt);
        return ApiResponse.ok(service.delete(user, patient.resolve(user), id, request));
    }

    @GetMapping("/{id}/revisions")
    @PreAuthorize(CategoryController.CAN_ACCESS)
    @Operation(summary = "Histórico de alterações de um registro", description = """
            Correções, verificações e exclusão, da mais recente para a mais antiga, com o conteúdo anterior. \
            De registro excluído, só o próprio paciente vê.""")
    public ApiResponse<HistoryPage<RevisionResponse>> revisions(
            @AuthenticationPrincipal Jwt jwt, @PathVariable PatientRef patient, @PathVariable UUID id,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        CurrentUser user = CurrentUser.from(jwt);
        return ApiResponse.ok(service.revisions(user, patient.resolve(user), id, page, size));
    }

    @PatchMapping("/{id}/verification")
    @PreAuthorize("hasAuthority('PATIENT_DATA_AUTHORIZED')")
    @Operation(summary = "Mudar a verificação (profissional autorizado)", description = "Não altera a origem do registro.")
    public ApiResponse<RecordHeader> verify(@AuthenticationPrincipal Jwt jwt, @PathVariable PatientRef patient,
                                            @PathVariable UUID id, @Valid @RequestBody VerificationRequest request) {
        CurrentUser user = CurrentUser.from(jwt);
        return ApiResponse.ok(service.changeVerification(user, patient.resolve(user), id, request.status()));
    }
}
