package br.vivamais.saude.modules.network;

import br.vivamais.saude.modules.network.controller.HealthUnitController;
import br.vivamais.saude.modules.network.dto.HealthUnitDtos.HealthUnitResponse;
import br.vivamais.saude.modules.network.entity.HealthUnitSource;
import br.vivamais.saude.modules.network.entity.HealthUnitType;
import br.vivamais.saude.modules.network.service.HealthUnitService;
import br.vivamais.saude.shared.exception.Exceptions.BusinessRuleException;
import br.vivamais.saude.shared.exception.Exceptions.NotFoundException;
import br.vivamais.saude.shared.exception.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Contrato HTTP do controller + envelope padrão de sucesso e de erro (via GlobalExceptionHandler real). */
@ExtendWith(MockitoExtension.class)
class HealthUnitControllerTest {

    @Mock HealthUnitService service;
    MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new HealthUnitController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void okResponseUsesEnvelope() throws Exception {
        UUID id = UUID.randomUUID();
        when(service.findById(id)).thenReturn(new HealthUnitResponse(id, "UBS Vila Nova", HealthUnitType.UBS,
                "Unidade Básica de Saúde", "Recife", "PE", "Rua A", null, null, List.of("Consultas"), -8.0, -34.8, null, HealthUnitSource.DEMONSTRACAO, null, null, false));

        mvc.perform(get("/api/v1/health-units/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.name").value("UBS Vila Nova"))
                .andExpect(jsonPath("$.data.type").value("UBS"))
                .andExpect(jsonPath("$.error").doesNotExist())
                .andExpect(jsonPath("$.timestamp").exists());
    }

    @Test
    void notFoundUsesErrorEnvelope() throws Exception {
        UUID id = UUID.randomUUID();
        when(service.findById(id)).thenThrow(new NotFoundException("Unidade de saúde"));

        mvc.perform(get("/api/v1/health-units/{id}", id))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.data").doesNotExist())
                .andExpect(jsonPath("$.error.code").value("RESOURCE_NOT_FOUND"))
                .andExpect(jsonPath("$.error.status").value(404))
                .andExpect(jsonPath("$.error.path").value("/api/v1/health-units/" + id));
    }

    @Test
    void malformedUuidIs400() throws Exception {
        mvc.perform(get("/api/v1/health-units/nao-e-uuid"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_PARAMETER"))
                .andExpect(jsonPath("$.error.fields[0].field").value("id"));
    }

    @Test
    void missingRequiredParamIs400() throws Exception {
        mvc.perform(get("/api/v1/health-units/nearby").param("lng", "-34.8"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_PARAMETER"))
                .andExpect(jsonPath("$.error.fields[0].field").value("lat"));
    }

    @Test
    void invalidEnumIs400() throws Exception {
        mvc.perform(get("/api/v1/health-units").param("type", "CLINICA"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.fields[0].field").value("type"));
    }

    @Test
    void businessRuleIs422() throws Exception {
        when(service.nearby(anyDouble(), anyDouble(), anyDouble(), any(), anyInt()))
                .thenThrow(new BusinessRuleException("INVALID_RADIUS", "O raio deve estar entre 0 e 50 km."));

        mvc.perform(get("/api/v1/health-units/nearby").param("lat", "-8").param("lng", "-34").param("radiusKm", "80"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error.code").value("INVALID_RADIUS"));
    }

    @Test
    void unexpectedErrorDoesNotLeakDetails() throws Exception {
        UUID id = UUID.randomUUID();
        when(service.findById(id)).thenThrow(new IllegalStateException("senha do banco: segredo"));

        mvc.perform(get("/api/v1/health-units/{id}", id))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.error.code").value("INTERNAL_ERROR"))
                .andExpect(jsonPath("$.error.message").value(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("segredo"))));
    }
}
