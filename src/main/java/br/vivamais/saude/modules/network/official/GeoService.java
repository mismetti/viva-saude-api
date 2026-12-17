package br.vivamais.saude.modules.network.official;

import br.vivamais.saude.shared.exception.Exceptions.BusinessRuleException;
import br.vivamais.saude.shared.exception.Exceptions.NotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Onde fica um ponto: estado e municípios, pelas malhas oficiais do IBGE guardadas no PostGIS.
 * As malhas são baixadas uma vez por estado, na primeira vez que alguém precisa delas.
 * A localização de quem busca é usada só nesta consulta ao banco: não é gravada nem enviada a terceiros.
 */
@Service
public class GeoService {

    private final GeoRepository repository;
    private final IbgeClient ibge;
    private final JsonMapper json;
    private final TransactionTemplate tx;
    private final Map<Integer, Object> locks = new ConcurrentHashMap<>();
    private final Object statesLock = new Object();

    public GeoService(GeoRepository repository, IbgeClient ibge, JsonMapper json, TransactionTemplate tx) {
        this.repository = repository;
        this.ibge = ibge;
        this.json = json;
        this.tx = tx;
    }

    /** Município que contém o ponto e os vizinhos alcançados pelo raio, do mais próximo ao mais distante. */
    public List<Municipality> municipalitiesNear(double lat, double lng, double radiusMeters, int limit) {
        int state = stateAt(lat, lng)
                .orElseThrow(() -> new BusinessRuleException("OUTSIDE_BRAZIL", "Essa localização não fica no Brasil."));
        ensureMunicipalities(state);
        List<Municipality> near = repository.municipalitiesNear(lat, lng, radiusMeters, limit);
        // Perto da divisa, o raio alcança outro estado: carrega a malha dele e busca de novo.
        List<Integer> otherStates = near.stream().map(m -> m.state().code()).filter(c -> c != state).distinct().toList();
        if (!otherStates.isEmpty()) {
            otherStates.forEach(this::ensureMunicipalities);
            near = repository.municipalitiesNear(lat, lng, radiusMeters, limit);
        }
        if (near.isEmpty()) {
            near = repository.municipalitiesNear(lat, lng, 20_000, 1);
        }
        return near;
    }

    public List<Municipality> municipalitiesOf(String uf) {
        BrazilianState state = BrazilianState.ofUf(uf).orElseThrow(() -> new NotFoundException("Estado"));
        ensureMunicipalities(state.code());
        return repository.municipalitiesOf(state.code());
    }

    public Municipality municipality(int code) {
        BrazilianState state = BrazilianState.ofCode(code / 100_000).orElseThrow(() -> new NotFoundException("Município"));
        ensureMunicipalities(state.code());
        return repository.municipality(code).orElseThrow(() -> new NotFoundException("Município"));
    }

    private Optional<Integer> stateAt(double lat, double lng) {
        ensureStates();
        return repository.stateAt(lat, lng);
    }

    private void ensureStates() {
        if (repository.hasStates()) {
            return;
        }
        synchronized (statesLock) {
            if (repository.hasStates()) {
                return;
            }
            JsonNode features = json.readTree(ibge.statesGeoJson()).path("features");
            tx.executeWithoutResult(_ -> {
                for (JsonNode f : features) {
                    int code = Integer.parseInt(f.path("properties").path("codarea").asString());
                    BrazilianState.ofCode(code).ifPresent(s ->
                            repository.saveState(code, s.name(), json.writeValueAsString(f.path("geometry"))));
                }
            });
        }
    }

    private void ensureMunicipalities(int stateCode) {
        if (repository.hasMunicipalities(stateCode)) {
            return;
        }
        synchronized (locks.computeIfAbsent(stateCode, _ -> new Object())) {
            if (repository.hasMunicipalities(stateCode)) {
                return;
            }
            String uf = BrazilianState.ofCode(stateCode).orElseThrow(() -> new NotFoundException("Estado")).name();
            Map<Integer, String> names = ibge.municipalityNames(stateCode);
            JsonNode features = json.readTree(ibge.municipalitiesGeoJson(stateCode)).path("features");
            tx.executeWithoutResult(_ -> {
                for (JsonNode f : features) {
                    int code = Integer.parseInt(f.path("properties").path("codarea").asString());
                    String name = names.get(code);
                    if (name != null) {
                        repository.saveMunicipality(code, name, stateCode, uf, json.writeValueAsString(f.path("geometry")));
                    }
                }
            });
        }
    }
}
