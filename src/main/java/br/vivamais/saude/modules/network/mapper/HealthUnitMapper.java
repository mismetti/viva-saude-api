package br.vivamais.saude.modules.network.mapper;

import br.vivamais.saude.modules.network.dto.HealthUnitDtos.HealthUnitResponse;
import br.vivamais.saude.modules.network.entity.HealthUnit;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class HealthUnitMapper {

    public HealthUnitResponse toResponse(HealthUnit u) {
        return new HealthUnitResponse(
                u.getId(),
                u.getName(),
                u.getType(),
                u.getType().label(),
                u.getMunicipality(),
                u.getState(),
                u.getAddress(),
                u.getPhone(),
                u.getOpeningHours(),
                List.copyOf(u.getServices()),
                u.getLatitude(),
                u.getLongitude(),
                u.getCnes(),
                u.getSource(),
                u.getMunicipalityCode(),
                u.getSourceUpdatedOn(),
                u.isLocationApproximate());
    }
}
