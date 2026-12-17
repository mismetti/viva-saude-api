package br.vivamais.saude.modules.privacy.controller;

import br.vivamais.saude.modules.privacy.dto.AccessLogEntryResponse;
import br.vivamais.saude.modules.privacy.service.PrivacyService;
import br.vivamais.saude.shared.api.ApiResponse;
import br.vivamais.saude.shared.api.PageResponse;
import br.vivamais.saude.shared.config.OpenApiConfig;
import br.vivamais.saude.shared.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/privacy")
@Tag(name = "Privacidade", description = "Direitos do titular (LGPD)")
@SecurityRequirement(name = OpenApiConfig.BEARER)
public class PrivacyController {

    private final PrivacyService service;

    public PrivacyController(PrivacyService service) {
        this.service = service;
    }

    @GetMapping("/me/access-log")
    @Operation(summary = "Quem acessou meus dados", description = "Eventos de auditoria em que o usuário autenticado é o titular.")
    public ApiResponse<PageResponse<AccessLogEntryResponse>> accessLog(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return ApiResponse.ok(service.accessLog(CurrentUser.from(jwt).id(), page, size));
    }
}
