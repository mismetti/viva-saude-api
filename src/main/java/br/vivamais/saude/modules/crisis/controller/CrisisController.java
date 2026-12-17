package br.vivamais.saude.modules.crisis.controller;

import br.vivamais.saude.modules.crisis.dto.CrisisDtos.CrisisGuidanceResponse;
import br.vivamais.saude.modules.crisis.dto.CrisisDtos.EmergencyContactResponse;
import br.vivamais.saude.modules.crisis.service.CrisisService;
import br.vivamais.saude.shared.api.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.util.List;

@RestController
@RequestMapping("/api/v1/crisis")
@Tag(name = "Ajuda em crises", description = "Telefones e orientações — acesso público")
public class CrisisController {

    private static final CacheControl CACHE = CacheControl.maxAge(Duration.ofHours(1)).cachePublic();

    private final CrisisService service;

    public CrisisController(CrisisService service) {
        this.service = service;
    }

    @GetMapping("/contacts")
    @Operation(summary = "Telefones úteis", description = "SAMU 192 e CVV 188 vêm marcados como destaque.")
    public ResponseEntity<ApiResponse<List<EmergencyContactResponse>>> contacts() {
        return ResponseEntity.ok().cacheControl(CACHE).body(ApiResponse.ok(service.contacts()));
    }

    @GetMapping("/guidance")
    @Operation(summary = "Orientações iniciais e onde buscar atendimento")
    public ResponseEntity<ApiResponse<CrisisGuidanceResponse>> guidance() {
        return ResponseEntity.ok().cacheControl(CACHE).body(ApiResponse.ok(service.guidance()));
    }
}
