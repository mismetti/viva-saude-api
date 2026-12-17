package br.vivamais.saude.modules.healthrecord.controller;

import br.vivamais.saude.modules.healthrecord.dto.HealthRecordDtos.HealthRecordResponse;
import br.vivamais.saude.modules.healthrecord.entity.HealthRecord;
import br.vivamais.saude.modules.healthrecord.service.CategoryRecordService;
import br.vivamais.saude.modules.patient.controller.PatientRef;
import br.vivamais.saude.shared.api.ApiResponse;
import br.vivamais.saude.shared.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.util.UUID;

/** Consulta individual, igual em todas as categorias. */
public abstract class CategoryController<E extends HealthRecord, D> {

    /** Primeira barreira, por perfil. Quem decide sobre cada paciente é a PatientAccessPolicy, no serviço. */
    static final String CAN_ACCESS = "hasAnyAuthority('PATIENT_DATA_SELF', 'PATIENT_DATA_AUTHORIZED')";

    static final String CORRECT = "Só quem fez o registro corrige, informando o motivo. A versão anterior fica guardada, "
            + "a origem não muda e a verificação volta ao estado inicial.";

    private final CategoryRecordService<E, D> records;

    protected CategoryController(CategoryRecordService<E, D> records) {
        this.records = records;
    }

    @GetMapping("/{id}")
    @PreAuthorize(CAN_ACCESS)
    @Operation(summary = "Consultar um registro", description = "Inclui os textos completos da categoria. Registro de outro paciente responde 404.")
    public ApiResponse<HealthRecordResponse<D>> find(@AuthenticationPrincipal Jwt jwt, @PathVariable PatientRef patient,
                                                     @PathVariable UUID id) {
        CurrentUser user = CurrentUser.from(jwt);
        return ApiResponse.ok(records.find(user, patient.resolve(user), id));
    }
}
