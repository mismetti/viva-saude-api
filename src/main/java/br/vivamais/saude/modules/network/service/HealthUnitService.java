package br.vivamais.saude.modules.network.service;

import br.vivamais.saude.modules.network.dto.HealthUnitDtos;
import br.vivamais.saude.modules.network.dto.HealthUnitDtos.HealthUnitResponse;
import br.vivamais.saude.modules.network.dto.HealthUnitDtos.MunicipalityResponse;
import br.vivamais.saude.modules.network.dto.HealthUnitDtos.NearbyHealthUnitResponse;
import br.vivamais.saude.modules.network.dto.HealthUnitDtos.NearbyHealthUnitsResponse;
import br.vivamais.saude.modules.network.dto.HealthUnitDtos.StateResponse;
import br.vivamais.saude.modules.network.entity.HealthUnit;
import br.vivamais.saude.modules.network.entity.HealthUnitType;
import br.vivamais.saude.modules.network.mapper.HealthUnitMapper;
import br.vivamais.saude.modules.network.official.BrazilianState;
import br.vivamais.saude.modules.network.official.CnesSyncService;
import br.vivamais.saude.modules.network.official.GeoService;
import br.vivamais.saude.modules.network.official.Municipality;
import br.vivamais.saude.modules.network.official.OfficialDataProperties;
import br.vivamais.saude.modules.network.repository.HealthUnitRepository;
import br.vivamais.saude.modules.network.repository.HealthUnitRepository.NearbyRow;
import br.vivamais.saude.modules.network.repository.HealthUnitSpecs;
import br.vivamais.saude.shared.api.PageResponse;
import br.vivamais.saude.shared.exception.Exceptions.BusinessRuleException;
import br.vivamais.saude.shared.exception.Exceptions.NotFoundException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Rede pública de saúde. Com a integração oficial ligada, as unidades vêm do CNES (sincronizadas por município,
 * sob demanda) e as fictícias do perfil local deixam de aparecer nas buscas.
 * <p>Sem transação longa aqui: a sincronização chama serviços externos e grava em transação própria.</p>
 */
@Service
public class HealthUnitService {

    public static final double MAX_RADIUS_KM = 50;
    public static final int NEARBY_LIMIT = 50;
    public static final int MAX_NEARBY_LIMIT = 200;

    private final HealthUnitRepository repository;
    private final HealthUnitMapper mapper;
    private final GeoService geo;
    private final CnesSyncService cnes;
    private final OfficialDataProperties official;
    /** Leitura (com os serviços de cada unidade, carregados sob demanda) numa transação só de leitura. */
    private final TransactionTemplate read;

    public HealthUnitService(HealthUnitRepository repository, HealthUnitMapper mapper, GeoService geo,
                             CnesSyncService cnes, OfficialDataProperties official, PlatformTransactionManager txManager) {
        this.repository = repository;
        this.mapper = mapper;
        this.geo = geo;
        this.cnes = cnes;
        this.official = official;
        this.read = new TransactionTemplate(txManager);
        this.read.setReadOnly(true);
    }

    public PageResponse<HealthUnitResponse> search(String name, String municipality, Integer municipalityCode,
                                                   HealthUnitType type, int page, int size) {
        if (municipalityCode != null && official.enabled()) {
            cnes.ensureFresh(geo.municipality(municipalityCode));
        }
        return read.execute(_ -> PageResponse.of(
                repository.findAll(HealthUnitSpecs.filter(name, municipality, municipalityCode, type, includeDemo()),
                        PageRequest.of(page, size, Sort.by("name"))),
                mapper::toResponse));
    }

    public HealthUnitResponse findById(UUID id) {
        return read.execute(_ -> repository.findById(id).filter(HealthUnit::isActive).map(mapper::toResponse))
                .orElseThrow(() -> new NotFoundException("Unidade de saúde"));
    }

    public NearbyHealthUnitsResponse nearby(double lat, double lng, double radiusKm, HealthUnitType type, int limit) {
        if (radiusKm <= 0 || radiusKm > MAX_RADIUS_KM) {
            throw new BusinessRuleException("INVALID_RADIUS", "O raio deve estar entre 0 e " + (int) MAX_RADIUS_KM + " km.");
        }
        MunicipalityResponse origin = null;
        if (official.enabled()) {
            List<Municipality> around = geo.municipalitiesNear(lat, lng, radiusKm * 1000, official.nearbyMunicipalities());
            cnes.ensureFresh(around);
            origin = around.stream().findFirst().map(HealthUnitService::toResponse).orElse(null);
        }
        List<NearbyHealthUnitResponse> items = read.execute(_ -> nearbyRows(lat, lng, radiusKm, type, limit));
        return new NearbyHealthUnitsResponse(origin, items, attribution());
    }

    private List<NearbyHealthUnitResponse> nearbyRows(double lat, double lng, double radiusKm, HealthUnitType type, int limit) {
        List<NearbyRow> rows = repository.findNearby(lat, lng, radiusKm * 1000, type == null ? null : type.name(),
                includeDemo(), Math.clamp(limit, 1, MAX_NEARBY_LIMIT));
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

    public List<StateResponse> states() {
        return Arrays.stream(BrazilianState.values())
                .map(s -> new StateResponse(s.name(), s.label(), s.code()))
                .sorted(Comparator.comparing(StateResponse::name))
                .toList();
    }

    public List<MunicipalityResponse> municipalities(String uf) {
        if (!official.enabled()) {
            throw new BusinessRuleException("OFFICIAL_DATA_DISABLED", "A consulta às fontes oficiais está desligada neste ambiente.");
        }
        return geo.municipalitiesOf(uf).stream().map(HealthUnitService::toResponse).toList();
    }

    /** Unidades fictícias só aparecem quando não há dados oficiais. */
    private boolean includeDemo() {
        return !official.enabled();
    }

    private String attribution() {
        return official.enabled() ? HealthUnitDtos.ATTRIBUTION : null;
    }

    private static MunicipalityResponse toResponse(Municipality m) {
        return new MunicipalityResponse(m.code(), m.name(), m.uf());
    }
}
