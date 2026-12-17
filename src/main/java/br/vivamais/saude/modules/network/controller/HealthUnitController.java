package br.vivamais.saude.modules.network.controller;

import br.vivamais.saude.modules.network.dto.HealthUnitDtos.HealthUnitResponse;
import br.vivamais.saude.modules.network.dto.HealthUnitDtos.MunicipalityResponse;
import br.vivamais.saude.modules.network.dto.HealthUnitDtos.NearbyHealthUnitsResponse;
import br.vivamais.saude.modules.network.dto.HealthUnitDtos.StateResponse;
import br.vivamais.saude.modules.network.entity.HealthUnitType;
import br.vivamais.saude.modules.network.service.HealthUnitService;
import br.vivamais.saude.shared.api.ApiResponse;
import br.vivamais.saude.shared.api.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** Catálogo público da rede de saúde: não exige login. */
@RestController
@RequestMapping("/api/v1/health-units")
@Tag(name = "Rede pública de saúde", description = "UBS, CAPS, UPAs e hospitais do CNES (Ministério da Saúde)")
public class HealthUnitController {

    private final HealthUnitService service;

    public HealthUnitController(HealthUnitService service) {
        this.service = service;
    }

    @GetMapping
    @Operation(summary = "Buscar unidades", description = """
            Filtros opcionais por nome (sem diferenciar acentos), município e tipo. Ordenado por nome. \
            Com municipalityCode (IBGE, 7 dígitos), as unidades do município são trazidas do CNES se ainda não estiverem atualizadas.""")
    public ApiResponse<PageResponse<HealthUnitResponse>> search(
            @RequestParam(required = false) @Size(max = 100) String name,
            @RequestParam(required = false) @Size(max = 120) String municipality,
            @RequestParam(required = false) @Min(1100000) @Max(5399999) Integer municipalityCode,
            @RequestParam(required = false) HealthUnitType type,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return ApiResponse.ok(service.search(name, municipality, municipalityCode, type, page, size));
    }

    @GetMapping("/nearby")
    @Operation(summary = "Unidades próximas", description = """
            Unidades num raio de até 50 km, da mais próxima para a mais distante. A localização é usada só nesta busca: \
            não é gravada nem enviada a terceiros (ao CNES vai apenas o código do município).""")
    public ApiResponse<NearbyHealthUnitsResponse> nearby(
            @RequestParam @DecimalMin("-90") @DecimalMax("90") @Parameter(example = "-8.0476") double lat,
            @RequestParam @DecimalMin("-180") @DecimalMax("180") @Parameter(example = "-34.877") double lng,
            @RequestParam(defaultValue = "5") @Parameter(description = "Raio em km") double radiusKm,
            @RequestParam(required = false) HealthUnitType type,
            @RequestParam(defaultValue = "50") @Min(1) @Max(200) int limit) {
        return ApiResponse.ok(service.nearby(lat, lng, radiusKm, type, limit));
    }

    @GetMapping("/states")
    @Operation(summary = "Estados", description = "As 27 unidades da Federação, com o código do IBGE.")
    public ApiResponse<List<StateResponse>> states() {
        return ApiResponse.ok(service.states());
    }

    @GetMapping("/states/{uf}/municipalities")
    @Operation(summary = "Municípios de um estado", description = "Nomes e códigos oficiais do IBGE.")
    public ApiResponse<List<MunicipalityResponse>> municipalities(@PathVariable @Pattern(regexp = "[A-Za-z]{2}") String uf) {
        return ApiResponse.ok(service.municipalities(uf));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Detalhe de uma unidade")
    public ApiResponse<HealthUnitResponse> findById(@PathVariable UUID id) {
        return ApiResponse.ok(service.findById(id));
    }
}
