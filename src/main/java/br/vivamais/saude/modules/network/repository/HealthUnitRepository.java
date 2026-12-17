package br.vivamais.saude.modules.network.repository;

import br.vivamais.saude.modules.network.entity.HealthUnit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface HealthUnitRepository extends JpaRepository<HealthUnit, UUID>, JpaSpecificationExecutor<HealthUnit> {

    /** Projeção da busca por proximidade: id e distância em metros. */
    interface NearbyRow {
        UUID getId();

        Double getDistanceMeters();
    }

    /** Unidades ativas num raio (metros) ao redor de um ponto, ordenadas pela distância. Usa o índice GiST. */
    @Query(value = """
            SELECT h.id AS id,
                   ST_Distance(h.location, ST_SetSRID(ST_MakePoint(:lng, :lat), 4326)::geography) AS distanceMeters
              FROM health_units h
             WHERE h.active
               AND ST_DWithin(h.location, ST_SetSRID(ST_MakePoint(:lng, :lat), 4326)::geography, :radius)
               AND (CAST(:type AS varchar) IS NULL OR h.unit_type = CAST(:type AS varchar))
               AND (:includeDemo OR h.source <> 'DEMONSTRACAO')
               AND NOT h.location_approximate
             ORDER BY distanceMeters
             LIMIT :limit
            """, nativeQuery = true)
    List<NearbyRow> findNearby(@Param("lat") double lat, @Param("lng") double lng, @Param("radius") double radiusMeters,
                               @Param("type") String type, @Param("includeDemo") boolean includeDemo, @Param("limit") int limit);
}
