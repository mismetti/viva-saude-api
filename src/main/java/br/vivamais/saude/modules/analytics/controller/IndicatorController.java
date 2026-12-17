package br.vivamais.saude.modules.analytics.controller;

import br.vivamais.saude.modules.analytics.dto.IndicatorDtos.UserIndicatorsResponse;
import br.vivamais.saude.modules.analytics.service.IndicatorService;
import br.vivamais.saude.shared.api.ApiResponse;
import br.vivamais.saude.shared.config.OpenApiConfig;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/indicators")
@Tag(name = "Indicadores", description = "Somente dados agregados. GESTOR e ADMIN (permissão INDICATORS_READ).")
@SecurityRequirement(name = OpenApiConfig.BEARER)
public class IndicatorController {

    private final IndicatorService service;

    public IndicatorController(IndicatorService service) {
        this.service = service;
    }

    @GetMapping("/users")
    @PreAuthorize("hasAuthority('INDICATORS_READ')")
    @Operation(summary = "Indicadores de contas", description = "Usuários ativos por perfil e contas novas em 30 dias, com supressão de grupos pequenos.")
    public ApiResponse<UserIndicatorsResponse> users() {
        return ApiResponse.ok(service.userIndicators());
    }
}
