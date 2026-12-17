package br.vivamais.saude.modules.network.dto;

import br.vivamais.saude.modules.network.entity.HealthUnitSource;
import br.vivamais.saude.modules.network.entity.HealthUnitType;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class HealthUnitDtos {

    private HealthUnitDtos() {
    }

    /** Texto de crédito das fontes oficiais, para mostrar junto da lista e do mapa. */
    public static final String ATTRIBUTION = "Fonte: CNES – Cadastro Nacional de Estabelecimentos de Saúde (Ministério da Saúde), "
            + "pela API de Dados Abertos do SUS. Limites municipais: IBGE.";

    public record HealthUnitResponse(
            UUID id,
            String name,
            HealthUnitType type,
            String typeLabel,
            String municipality,
            String state,
            String address,
            String phone,
            String openingHours,
            List<String> services,
            double latitude,
            double longitude,
            @Schema(description = "Código CNES (7 dígitos), quando a unidade veio do CNES") String cnes,
            @Schema(description = "CNES (dado oficial) ou DEMONSTRACAO (unidade fictícia do perfil local)") HealthUnitSource source,
            @Schema(description = "Código IBGE do município (7 dígitos)") Integer municipalityCode,
            @Schema(description = "Data da última atualização no CNES") LocalDate sourceUpdatedOn,
            @Schema(description = "A coordenada do CNES é um ponto genérico: não use no mapa nem para calcular distância")
            boolean locationApproximate) {
    }

    public record NearbyHealthUnitResponse(HealthUnitResponse unit, long distanceMeters) {
    }

    public record MunicipalityResponse(int code, String name, String uf) {
    }

    public record StateResponse(String uf, String name, int code) {
    }

    @Schema(description = "Unidades próximas. A localização enviada não é gravada.")
    public record NearbyHealthUnitsResponse(
            @Schema(description = "Município onde fica o ponto buscado (ausente sem a integração oficial)") MunicipalityResponse origin,
            List<NearbyHealthUnitResponse> items,
            String attribution) {
    }
}
