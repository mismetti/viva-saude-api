package br.vivamais.saude.modules.healthrecord.controller;

import br.vivamais.saude.modules.healthrecord.dto.HealthRecordDtos.CorrectionRequest;
import br.vivamais.saude.modules.healthrecord.dto.HealthRecordDtos.HealthRecordRequest;
import br.vivamais.saude.modules.healthrecord.dto.HealthRecordDtos.HealthRecordResponse;
import br.vivamais.saude.modules.healthrecord.entity.HealthRecord;
import br.vivamais.saude.modules.healthrecord.service.CategoryRecordService;
import br.vivamais.saude.modules.patient.controller.PatientRef;
import br.vivamais.saude.shared.api.ApiResponse;
import br.vivamais.saude.shared.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;

import java.util.UUID;

/** Acrescenta criação e correção por JSON, iguais em todas as categorias menos documentos. */
public abstract class WritableCategoryController<E extends HealthRecord, D> extends CategoryController<E, D> {

    private final CategoryRecordService<E, D> records;

    protected WritableCategoryController(CategoryRecordService<E, D> records) {
        super(records);
        this.records = records;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(CAN_ACCESS)
    @Operation(summary = "Registrar", description = """
            Paciente: origem PACIENTE e NAO_VERIFICADO. Profissional autorizado: origem PROFISSIONAL_SAUDE por padrão. \
            Responsável e data do registro são definidos pelo servidor.""")
    public ApiResponse<HealthRecordResponse<D>> create(@AuthenticationPrincipal Jwt jwt, @PathVariable PatientRef patient,
                                                       @Valid @RequestBody HealthRecordRequest<D> request) {
        CurrentUser user = CurrentUser.from(jwt);
        return ApiResponse.ok(records.create(user, patient.resolve(user), request));
    }

    @PutMapping("/{id}")
    @PreAuthorize(CAN_ACCESS)
    @Operation(summary = "Corrigir", description = CORRECT)
    public ApiResponse<HealthRecordResponse<D>> correct(@AuthenticationPrincipal Jwt jwt, @PathVariable PatientRef patient,
                                                        @PathVariable UUID id, @Valid @RequestBody CorrectionRequest<D> request) {
        CurrentUser user = CurrentUser.from(jwt);
        return ApiResponse.ok(records.correct(user, patient.resolve(user), id, request));
    }
}
