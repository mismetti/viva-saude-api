package br.vivamais.saude.modules.network.official;

import br.vivamais.saude.modules.network.entity.HealthUnitType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.Semaphore;
import java.util.function.Supplier;

/**
 * Traz as unidades de um município do CNES para o banco local. Cada município é sincronizado de novo
 * depois de {@code app.official-data.refresh-after}. Se o CNES estiver fora do ar e já houver dados,
 * a busca segue com o que está gravado.
 */
@Service
public class CnesSyncService {

    private static final Logger log = LoggerFactory.getLogger(CnesSyncService.class);
    /** Páginas buscadas ao mesmo tempo para um mesmo tipo de unidade. */
    private static final int PAGES_PER_WAVE = 3;
    /** Limite de segurança: 2.000 estabelecimentos de um tipo num município. */
    private static final int MAX_PAGES = 100;

    private final CnesClient cnes;
    private final NamedParameterJdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final OfficialDataProperties props;
    private final Clock clock;
    private final Semaphore permits;
    private final Map<Integer, Object> locks = new ConcurrentHashMap<>();

    public CnesSyncService(CnesClient cnes, NamedParameterJdbcTemplate jdbc, TransactionTemplate tx,
                           OfficialDataProperties props, Clock clock) {
        this.cnes = cnes;
        this.jdbc = jdbc;
        this.tx = tx;
        this.props = props;
        this.clock = clock;
        this.permits = new Semaphore(props.maxConcurrentCalls());
    }

    /** Resultado de uma sincronização: unidades gravadas e estabelecimentos descartados (tipo, coordenada ou esfera). */
    public record SyncResult(int units, int skipped) {
    }

    /** Sincroniza os municípios que precisam, em paralelo. */
    public void ensureFresh(Collection<Municipality> municipalities) {
        List<Municipality> stale = municipalities.stream().filter(m -> !isFresh(m.code())).toList();
        if (stale.isEmpty()) {
            return;
        }
        try (ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<?>> futures = stale.stream().<Future<?>>map(m -> pool.submit(() -> ensureFresh(m))).toList();
            for (Future<?> f : futures) {
                await(f);
            }
        }
    }

    public void ensureFresh(Municipality m) {
        if (isFresh(m.code())) {
            return;
        }
        synchronized (locks.computeIfAbsent(m.code(), _ -> new Object())) {
            if (isFresh(m.code())) {
                return;
            }
            try {
                SyncResult r = sync(m);
                log.info("CNES: {} unidades sincronizadas para o município {} ({} descartadas)", r.units(), m.code(), r.skipped());
            } catch (OfficialDataUnavailableException e) {
                if (lastSync(m.code()) == null) {
                    throw e;
                }
                log.warn("CNES indisponível; usando os dados já gravados do município {}", m.code());
            }
        }
    }

    SyncResult sync(Municipality m) {
        List<CnesEstablishment> all = fetchAll(m.cnesCode());
        Map<Integer, CnesEstablishment> accepted = new LinkedHashMap<>();
        for (CnesEstablishment e : all) {
            if (CnesMapping.accepts(e)) {
                accepted.putIfAbsent(e.cnesCode(), e);
            }
        }
        Set<Integer> approximate = CnesMapping.approximateLocations(accepted.values());
        tx.executeWithoutResult(_ -> {
            for (CnesEstablishment e : accepted.values()) {
                upsert(e, m, approximate.contains(e.cnesCode()));
            }
            if (!accepted.isEmpty()) {
                // Saiu do CNES (ou deixou de ser aceito): não aparece mais, mas registros antigos mantêm a referência.
                jdbc.update("""
                        UPDATE health_units SET active = FALSE, updated_at = now()
                         WHERE source = 'CNES' AND municipality_code = :m AND active AND NOT (cnes IN (:seen))
                        """, new MapSqlParameterSource("m", m.code())
                        .addValue("seen", accepted.keySet().stream().map(CnesMapping::cnes).toList()));
            }
            // Coordenada fora do município (com folga de 2 km pela malha simplificada): também não é confiável.
            jdbc.update("""
                    UPDATE health_units h SET location_approximate = TRUE
                      FROM geo_municipalities g
                     WHERE g.code = :m AND h.source = 'CNES' AND h.municipality_code = :m AND NOT h.location_approximate
                       AND NOT ST_DWithin(h.location, g.boundary::geography, 2000)
                    """, new MapSqlParameterSource("m", m.code()));
            jdbc.update("""
                    INSERT INTO cnes_municipality_sync (municipality_code, synced_at, units, skipped)
                    VALUES (:m, :at, :units, :skipped)
                    ON CONFLICT (municipality_code) DO UPDATE
                       SET synced_at = EXCLUDED.synced_at, units = EXCLUDED.units, skipped = EXCLUDED.skipped
                    """, new MapSqlParameterSource("m", m.code()).addValue("at", Timestamp.from(clock.instant()))
                    .addValue("units", accepted.size()).addValue("skipped", all.size() - accepted.size()));
        });
        return new SyncResult(accepted.size(), all.size() - accepted.size());
    }

    private List<CnesEstablishment> fetchAll(int municipality6) {
        try (ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<List<CnesEstablishment>>> perType = CnesMapping.TYPES.keySet().stream()
                    .map(type -> pool.submit(() -> fetchType(municipality6, type))).toList();
            List<CnesEstablishment> all = new ArrayList<>();
            for (Future<List<CnesEstablishment>> f : perType) {
                all.addAll(await(f));
            }
            return all;
        }
    }

    /** Páginas de um tipo, algumas por vez, até vir uma página incompleta. */
    private List<CnesEstablishment> fetchType(int municipality6, int type) {
        List<CnesEstablishment> out = new ArrayList<>();
        try (ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int page = 0; page < MAX_PAGES; page += PAGES_PER_WAVE) {
                List<Future<List<CnesEstablishment>>> wave = new ArrayList<>();
                for (int p = page; p < page + PAGES_PER_WAVE; p++) {
                    int offset = p * CnesClient.PAGE_SIZE;
                    wave.add(pool.submit(() -> call(() -> cnes.establishments(municipality6, type, offset))));
                }
                boolean last = false;
                for (Future<List<CnesEstablishment>> f : wave) {
                    List<CnesEstablishment> items = await(f);
                    out.addAll(items);
                    last |= items.size() < CnesClient.PAGE_SIZE;
                }
                if (last) {
                    return out;
                }
            }
        }
        return out;
    }

    private void upsert(CnesEstablishment e, Municipality m, boolean approximate) {
        HealthUnitType type = CnesMapping.type(e);
        MapSqlParameterSource p = new MapSqlParameterSource()
                .addValue("cnes", CnesMapping.cnes(e.cnesCode()))
                .addValue("name", CnesMapping.name(e))
                .addValue("type", type.name())
                .addValue("municipality", m.name())
                .addValue("uf", m.uf())
                .addValue("address", CnesMapping.address(e))
                .addValue("phone", CnesMapping.phone(e).orElse(null))
                .addValue("hours", CnesMapping.openingHours(e).orElse(null))
                .addValue("lat", e.latitude())
                .addValue("lng", e.longitude())
                .addValue("code", m.code())
                .addValue("typeCode", e.typeCode())
                .addValue("updatedOn", e.updatedOn())
                .addValue("approximate", approximate);
        UUID id = jdbc.queryForObject("""
                INSERT INTO health_units (cnes, name, unit_type, municipality, state, address, phone, opening_hours,
                                          latitude, longitude, active, source, municipality_code, cnes_type_code, source_updated_on,
                                          location_approximate)
                VALUES (:cnes, :name, :type, :municipality, :uf, :address, :phone, :hours,
                        :lat, :lng, TRUE, 'CNES', :code, :typeCode, :updatedOn, :approximate)
                ON CONFLICT (cnes) DO UPDATE
                   SET name = EXCLUDED.name, unit_type = EXCLUDED.unit_type, municipality = EXCLUDED.municipality,
                       state = EXCLUDED.state, address = EXCLUDED.address, phone = EXCLUDED.phone,
                       opening_hours = EXCLUDED.opening_hours, latitude = EXCLUDED.latitude, longitude = EXCLUDED.longitude,
                       active = TRUE, source = 'CNES', municipality_code = EXCLUDED.municipality_code,
                       cnes_type_code = EXCLUDED.cnes_type_code, source_updated_on = EXCLUDED.source_updated_on,
                       location_approximate = EXCLUDED.location_approximate,
                       updated_at = now()
                RETURNING id
                """, p, UUID.class);
        jdbc.update("DELETE FROM health_unit_services WHERE health_unit_id = :id", new MapSqlParameterSource("id", id));
        for (String service : CnesMapping.services(e, type)) {
            jdbc.update("INSERT INTO health_unit_services (health_unit_id, service) VALUES (:id, :s) ON CONFLICT DO NOTHING",
                    new MapSqlParameterSource("id", id).addValue("s", service));
        }
    }

    private boolean isFresh(int municipalityCode) {
        Instant last = lastSync(municipalityCode);
        return last != null && last.plus(props.refreshAfter()).isAfter(clock.instant());
    }

    private Instant lastSync(int municipalityCode) {
        List<Timestamp> r = jdbc.queryForList("SELECT synced_at FROM cnes_municipality_sync WHERE municipality_code = :m",
                new MapSqlParameterSource("m", municipalityCode), Timestamp.class);
        return r.isEmpty() ? null : r.getFirst().toInstant();
    }

    /** Uma chamada ao CNES, respeitando o limite de chamadas simultâneas. */
    private <T> T call(Supplier<T> s) {
        try {
            permits.acquire();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new OfficialDataUnavailableException("o CNES");
        }
        try {
            return s.get();
        } finally {
            permits.release();
        }
    }

    private static <T> T await(Future<T> f) {
        try {
            return f.get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new OfficialDataUnavailableException("o CNES");
        } catch (ExecutionException e) {
            if (e.getCause() instanceof RuntimeException re) {
                throw re;
            }
            throw new OfficialDataUnavailableException("o CNES");
        }
    }
}
