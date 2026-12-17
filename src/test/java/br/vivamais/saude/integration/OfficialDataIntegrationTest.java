package br.vivamais.saude.integration;

import br.vivamais.saude.modules.network.official.CnesClient;
import br.vivamais.saude.modules.network.official.CnesEstablishment;
import br.vivamais.saude.modules.network.official.IbgeClient;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.JsonNode;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Rede SUS com a integração oficial ligada, usando CNES e IBGE falsos (sem internet):
 * malhas no PostGIS, sincronização por município, cache e unidades fictícias escondidas.
 */
class OfficialDataIntegrationTest extends IntegrationTestSupport {

    static final AtomicInteger CNES_CALLS = new AtomicInteger();

    @DynamicPropertySource
    static void officialData(DynamicPropertyRegistry r) {
        r.add("app.official-data.enabled", () -> "true");
    }

    @TestConfiguration
    static class FakeSources {

        /** Estado 26 (PE): um quadrado. Recife e Olinda: dois retângulos lado a lado. */
        @Bean
        @Primary
        IbgeClient fakeIbge() {
            return new IbgeClient() {
                @Override
                public String statesGeoJson() {
                    return collection(feature("26", square(-35.5, -8.5, -34.5, -7.5)));
                }

                @Override
                public String municipalitiesGeoJson(int stateCode) {
                    return collection(feature("2611606", square(-35.0, -8.2, -34.8, -7.9)),
                            feature("2609600", square(-34.8, -8.05, -34.7, -7.95)));
                }

                @Override
                public Map<Integer, String> municipalityNames(int stateCode) {
                    return Map.of(2611606, "Recife", 2609600, "Olinda");
                }
            };
        }

        @Bean
        @Primary
        CnesClient fakeCnes() {
            return (municipality6, type, offset) -> {
                CNES_CALLS.incrementAndGet();
                if (offset > 0) {
                    return List.of();
                }
                if (municipality6 == 261160 && type == 2) {
                    return List.of(est(9000001, "USF SAO JOSE", 2, "SIM", "MUNICIPAL", -8.060, -34.880),
                            est(9000002, "UBS SEM COORDENADA", 2, "SIM", "MUNICIPAL", null, null),
                            // cadastrada em Recife, mas com coordenada a ~25 km do limite do município
                            est(9000006, "USF FORA DO LIMITE", 2, "SIM", "MUNICIPAL", -8.420, -34.880));
                }
                if (municipality6 == 261160 && type == 70) {
                    return List.of(est(9000003, "CAPS AD III RECIFE", 70, "NAO", "MUNICIPAL", -8.065, -34.885),
                            est(9000004, "CLINICA PARTICULAR", 70, "NAO", "PRIVADA", -8.061, -34.881));
                }
                if (municipality6 == 260960 && type == 73) {
                    return List.of(est(9000005, "UPA 24H OLINDA", 73, "SIM", "ESTADUAL", -8.000, -34.760));
                }
                return List.of();
            };
        }
    }

    static CnesEstablishment est(int cnes, String name, int type, String sus, String sphere, Double lat, Double lng) {
        return new CnesEstablishment(cnes, name, type, "RUA DO TESTE", "10", "CENTRO", null, "(81)30000000", lat, lng,
                "03", null, sus, sphere, false, false, false, false, 0, LocalDate.of(2026, 1, 10));
    }

    static String square(double minLng, double minLat, double maxLng, double maxLat) {
        return "{\"type\":\"Polygon\",\"coordinates\":[[[%s,%s],[%s,%s],[%s,%s],[%s,%s],[%s,%s]]]}".formatted(
                minLng, minLat, maxLng, minLat, maxLng, maxLat, minLng, maxLat, minLng, minLat);
    }

    static String feature(String code, String geometry) {
        return "{\"type\":\"Feature\",\"properties\":{\"codarea\":\"" + code + "\"},\"geometry\":" + geometry + "}";
    }

    static String collection(String... features) {
        return "{\"type\":\"FeatureCollection\",\"features\":[" + String.join(",", features) + "]}";
    }

    @AfterEach
    void cleanUp() {
        // O banco é compartilhado com os outros testes: nada do CNES falso pode sobrar.
        jdbc.update("DELETE FROM health_units WHERE source = 'CNES'");
        jdbc.update("DELETE FROM cnes_municipality_sync");
        jdbc.update("DELETE FROM geo_municipalities");
        jdbc.update("DELETE FROM geo_states");
        CNES_CALLS.set(0);
    }

    @Test
    void listsMunicipalitiesOfAStateFromIbge() throws Exception {
        Res r = get("/api/v1/health-units/states/pe/municipalities", null);
        assertThat(r.status()).isEqualTo(200);
        assertThat(r.data().findValuesAsString("name")).containsExactly("Olinda", "Recife");
    }

    @Test
    void nearbySyncsCnesOnceHidesDemoUnitsAndKeepsOnlyPublicOrSusUnits() throws Exception {
        Res r = get("/api/v1/health-units/nearby?lat=-8.06&lng=-34.88&radiusKm=20", null);

        assertThat(r.status()).isEqualTo(200);
        assertThat(r.data().path("origin").path("name").asString()).isEqualTo("Recife");
        assertThat(r.data().path("attribution").asString()).contains("CNES");
        JsonNode items = r.data().path("items");
        assertThat(items.findValuesAsString("name")).containsExactly("USF Sao Jose", "CAPS AD III Recife", "UPA 24H Olinda");
        JsonNode first = items.get(0).path("unit");
        assertThat(first.path("source").asString()).isEqualTo("CNES");
        assertThat(first.path("cnes").asString()).isEqualTo("9000001");
        assertThat(first.path("municipalityCode").asInt()).isEqualTo(2611606);
        assertThat(first.path("openingHours").asString()).isEqualTo("Manhã e tarde");
        assertThat(items.get(1).path("unit").path("type").asString()).isEqualTo("CAPS_AD");

        int calls = CNES_CALLS.get();
        assertThat(calls).isPositive();
        get("/api/v1/health-units/nearby?lat=-8.06&lng=-34.88&radiusKm=20", null);
        assertThat(CNES_CALLS.get()).as("segunda busca usa o cache").isEqualTo(calls);
    }

    @Test
    void searchByMunicipalityCodeIgnoresAccents() throws Exception {
        Res r = get("/api/v1/health-units?municipalityCode=2611606&name=s%C3%A3o", null);
        assertThat(r.status()).isEqualTo(200);
        assertThat(r.data().path("items").findValuesAsString("name")).containsExactly("USF Sao Jose");
    }

    @Test
    void unitWhoseCoordinateFallsOutsideItsMunicipalityIsFlaggedAndLeftOffTheMap() throws Exception {
        Res list = get("/api/v1/health-units?municipalityCode=2611606&name=limite", null);
        JsonNode unit = list.data().path("items").get(0);
        assertThat(unit.path("name").asString()).isEqualTo("USF Fora do Limite");
        assertThat(unit.path("locationApproximate").asBoolean()).isTrue();

        Res near = get("/api/v1/health-units/nearby?lat=-8.42&lng=-34.88&radiusKm=1", null);
        assertThat(near.data().path("items").size()).isZero();
    }

    @Test
    void locationOutsideBrazilIsRejected() throws Exception {
        Res r = get("/api/v1/health-units/nearby?lat=48.85&lng=2.35&radiusKm=5", null);
        assertThat(r.status()).isEqualTo(422);
        assertThat(r.body().path("error").path("code").asString()).isEqualTo("OUTSIDE_BRAZIL");
    }
}
