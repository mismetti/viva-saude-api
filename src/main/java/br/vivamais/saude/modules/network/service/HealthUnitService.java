package br.vivamais.saude.modules.network.service;

import br.vivamais.saude.modules.network.dto.HealthUnitDtos.HealthUnitResponse;
import br.vivamais.saude.modules.network.dto.HealthUnitDtos.NearbyHealthUnitResponse;
import br.vivamais.saude.modules.network.entity.HealthUnit;
import br.vivamais.saude.modules.network.entity.HealthUnitType;
import br.vivamais.saude.modules.network.mapper.HealthUnitMapper;
import br.vivamais.saude.modules.network.repository.HealthUnitRepository;
import br.vivamais.saude.modules.network.repository.HealthUnitRepository.NearbyRow;
import br.vivamais.saude.modules.network.repository.HealthUnitSpecs;
import br.vivamais.saude.shared.api.PageResponse;
import br.vivamais.saude.shared.exception.Exceptions.BusinessRuleException;
import br.vivamais.saude.shared.exception.Exceptions.NotFoundException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class HealthUnitService {

    public static final double MAX_RADIUS_KM = 50;
    public static final int NEARBY_LIMIT = 20;

    private final HealthUnitRepository repository;
    private final HealthUnitMapper mapper;

    public HealthUnitService(HealthUnitRepository repository, HealthUnitMapper mapper) {
        this.repository = repository;
        this.mapper = mapper;
    }

    public PageResponse<HealthUnitResponse> search(String name, String municipality, HealthUnitType type, int page, int size) {
        return PageResponse.of(
                repository.findAll(HealthUnitSpecs.filter(name, municipality, type), PageRequest.of(page, size, Sort.by("name"))),
                mapper::toResponse);
    }

    public HealthUnitResponse findById(UUID id) {
        return repository.findById(id).filter(HealthUnit::isActive).map(mapper::toResponse)
                .orElseThrow(() -> new NotFoundException("Unidade de saúde"));
    }

    public List<NearbyHealthUnitResponse> nearby(double lat, double lng, double radiusKm, HealthUnitType type) {
        if (radiusKm <= 0 || radiusKm > MAX_RADIUS_KM) {
            throw new BusinessRuleException("INVALID_RADIUS", "O raio deve estar entre 0 e " + (int) MAX_RADIUS_KM + " km.");
        }
        List<NearbyRow> rows = repository.findNearby(lat, lng, radiusKm * 1000, type == null ? null : type.name(), NEARBY_LIMIT);
        if (rows.isEmpty()) {
            return List.of();
        }
        Map<UUID, HealthUnit> byId = repository.findAllById(rows.stream().map(NearbyRow::getId).toList()).stream()
                .collect(Collectors.toMap(HealthUnit::getId, Function.identity()));
        // Mantém a ordem por distância devolvida pelo banco.
        return rows.stream()
                .filter(r -> byId.containsKey(r.getId()))
                .map(r -> new NearbyHealthUnitResponse(mapper.toResponse(byId.get(r.getId())), Math.round(r.getDistanceMeters())))
                .toList();
    }
}
