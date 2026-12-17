package br.vivamais.saude.modules.network.official;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/** Limites territoriais do IBGE no PostGIS. As geometrias chegam em GeoJSON e são normalizadas para MultiPolygon. */
@Repository
public class GeoRepository {

    private static final RowMapper<Municipality> MUNICIPALITY =
            (rs, _) -> new Municipality(rs.getInt("code"), rs.getString("name"), rs.getString("uf"));

    private final NamedParameterJdbcTemplate jdbc;

    public GeoRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public boolean hasStates() {
        return Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM geo_states)", new MapSqlParameterSource(), Boolean.class));
    }

    public boolean hasMunicipalities(int stateCode) {
        return Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM geo_municipalities WHERE state_code = :s)",
                new MapSqlParameterSource("s", stateCode), Boolean.class));
    }

    public void saveState(int code, String uf, String geoJsonGeometry) {
        jdbc.update("""
                INSERT INTO geo_states (code, uf, boundary)
                VALUES (:code, :uf, ST_Multi(ST_SetSRID(ST_GeomFromGeoJSON(:geom), 4326)))
                ON CONFLICT (code) DO NOTHING
                """, new MapSqlParameterSource().addValue("code", code).addValue("uf", uf).addValue("geom", geoJsonGeometry));
    }

    public void saveMunicipality(int code, String name, int stateCode, String uf, String geoJsonGeometry) {
        jdbc.update("""
                INSERT INTO geo_municipalities (code, name, state_code, uf, boundary)
                VALUES (:code, :name, :state, :uf, ST_Multi(ST_SetSRID(ST_GeomFromGeoJSON(:geom), 4326)))
                ON CONFLICT (code) DO UPDATE SET name = EXCLUDED.name
                """, new MapSqlParameterSource().addValue("code", code).addValue("name", name)
                .addValue("state", stateCode).addValue("uf", uf).addValue("geom", geoJsonGeometry));
    }

    /** Estado que contém o ponto; na falta (costa, malha simplificada), o mais próximo a até 20 km. */
    public Optional<Integer> stateAt(double lat, double lng) {
        List<Integer> r = jdbc.queryForList("""
                SELECT code FROM geo_states
                 WHERE ST_DWithin(boundary::geography, ST_SetSRID(ST_MakePoint(:lng, :lat), 4326)::geography, 20000)
                 ORDER BY ST_Distance(boundary::geography, ST_SetSRID(ST_MakePoint(:lng, :lat), 4326)::geography)
                 LIMIT 1
                """, point(lat, lng), Integer.class);
        return r.stream().findFirst();
    }

    /** Municípios a até {@code radiusMeters} do ponto, do mais próximo (o que contém o ponto vem primeiro). */
    public List<Municipality> municipalitiesNear(double lat, double lng, double radiusMeters, int limit) {
        return jdbc.query("""
                SELECT code, name, uf FROM geo_municipalities
                 WHERE ST_DWithin(boundary::geography, ST_SetSRID(ST_MakePoint(:lng, :lat), 4326)::geography, :radius)
                 ORDER BY ST_Distance(boundary::geography, ST_SetSRID(ST_MakePoint(:lng, :lat), 4326)::geography), code
                 LIMIT :limit
                """, point(lat, lng).addValue("radius", radiusMeters).addValue("limit", limit), MUNICIPALITY);
    }

    public List<Municipality> municipalitiesOf(int stateCode) {
        return jdbc.query("SELECT code, name, uf FROM geo_municipalities WHERE state_code = :s ORDER BY name",
                new MapSqlParameterSource("s", stateCode), MUNICIPALITY);
    }

    public Optional<Municipality> municipality(int code) {
        return jdbc.query("SELECT code, name, uf FROM geo_municipalities WHERE code = :c",
                new MapSqlParameterSource("c", code), MUNICIPALITY).stream().findFirst();
    }

    private static MapSqlParameterSource point(double lat, double lng) {
        return new MapSqlParameterSource().addValue("lat", lat).addValue("lng", lng);
    }
}
