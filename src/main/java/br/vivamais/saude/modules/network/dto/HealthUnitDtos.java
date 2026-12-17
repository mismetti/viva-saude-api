package br.vivamais.saude.modules.network.dto;

import br.vivamais.saude.modules.network.entity.HealthUnitType;

import java.util.List;
import java.util.UUID;

public final class HealthUnitDtos {

    private HealthUnitDtos() {
    }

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
            double longitude) {
    }

    public record NearbyHealthUnitResponse(HealthUnitResponse unit, long distanceMeters) {
    }
}
