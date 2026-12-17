package br.vivamais.saude.modules.analytics.controller;

import br.vivamais.saude.modules.analytics.dto.IndicatorDtos.HealthIndicatorsResponse;
import br.vivamais.saude.modules.analytics.dto.IndicatorDtos.ServiceCategory;
import br.vivamais.saude.modules.analytics.service.HealthIndicatorService;
import br.vivamais.saude.shared.security.CurrentUser;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.RequestParam;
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
@Tag(name = "Indicadores", description = "Somente dados agregados e anonimizados, com supressão de grupos pequenos.")
@SecurityRequirement(name = OpenApiConfig.BEARER)
public class IndicatorController {

    private final IndicatorService service;
    private final HealthIndicatorService health;

    public IndicatorController(IndicatorService service, HealthIndicatorService health) {
        this.service = service;
        this.health = health;
    }

    @GetMapping("/health")
    @PreAuthorize("hasAuthority('HEALTH_INDICATORS_READ')")
    @Operation(summary = "Estatísticas de saúde (PROFISSIONAL_SAUDE, GESTOR e ADMIN)", description = """
            Atendimentos e encaminhamentos do prontuário, anonimizados e agregados (LGPD art. 12). Só registros \
            oficiais e não excluídos; datas no mês, idade em faixa, unidade no município. Grupos com menos pessoas \
            que app.privacy.min-group-size saem com count nulo, inclusive por supressão complementar.""")
    public ApiResponse<HealthIndicatorsResponse> health(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue = "12") @Min(1) @Max(24) int months,
            @RequestParam(required = false) @Size(max = 120) String municipality,
            @RequestParam(required = false) ServiceCategory category) {
        return ApiResponse.ok(health.health(CurrentUser.from(jwt), months, municipality, category));
    }

    @GetMapping("/users")
    @PreAuthorize("hasAuthority('INDICATORS_READ')")
    @Operation(summary = "Indicadores de contas", description = "Usuários ativos por perfil e contas novas em 30 dias, com supressão de grupos pequenos.")
    public ApiResponse<UserIndicatorsResponse> users() {
        return ApiResponse.ok(service.userIndicators());
    }
}
