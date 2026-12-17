package br.vivamais.saude.modules.network;

import br.vivamais.saude.modules.network.entity.HealthUnitType;
import br.vivamais.saude.modules.network.official.CnesEstablishment;
import br.vivamais.saude.modules.network.official.CnesMapping;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class CnesMappingTest {

    static CnesEstablishment est(int type, String name, String sus, String sphere, Double lat, Double lng, String shift) {
        return new CnesEstablishment(396, name, type, "AV PROFESSOR MORAES REGO", "1235", "CIDADE UNIVERSITARIA", "50740900",
                "(81)21263633", lat, lng, shift, null, sus, sphere, true, true, false, false, 261160, LocalDate.of(2025, 9, 3));
    }

    static CnesEstablishment est(int type, String name) {
        return est(type, name, "SIM", "MUNICIPAL", -8.05, -34.9, "03");
    }

    @ParameterizedTest
    @CsvSource({
            "2, USF ALTO DOS INDIOS, UBS",
            "1, UAP TAPUGI, UBS",
            "70, CAPS AD III SANTA CRUZ DO CAPIBARIBE, CAPS_AD",
            "70, US 318 CAPS CPTRA CENTRO DE PREV TRAT E REAB DE ALCOOLISMO, CAPS_AD",
            "70, US 119 CAPS INFANTIL MARCELA LUCENA, CAPS_IJ",
            "70, CAPS INFANTO JUVENIL MR THIAGO, CAPS_IJ",
            "70, CAPSi ESPACO AZUL, CAPS_IJ",
            // CAPS I é porte do serviço, não infantil
            "70, CAPS I CICERO MOTA DE ARRUDA, CAPS",
            "70, CENTRO DE ATENCAO PSICOSSOCIAL ESPACO NISE DA SILVEIRA, CAPS",
            "73, UPA 24H, UPA",
            "5, HOSPITAL DAS CLINICAS, HOSPITAL",
            "62, INTENSIVA DAY HOSPITAL, HOSPITAL"})
    void classifiesByCnesTypeAndName(int type, String name, HealthUnitType expected) {
        assertThat(CnesMapping.type(est(type, name))).isEqualTo(expected);
    }

    @Test
    void acceptsPublicUnitsEvenWhenSusFlagIsMissing() {
        // Acontece com CAPS municipais: esfera pública, mas "atendimento SUS" = NAO no CNES.
        assertThat(CnesMapping.accepts(est(70, "CAPS", "NAO", "MUNICIPAL", -8.05, -34.9, "03"))).isTrue();
        assertThat(CnesMapping.accepts(est(5, "HOSPITAL PRIVADO SUS", "SIM", "PRIVADA", -8.05, -34.9, "06"))).isTrue();
    }

    @Test
    void rejectsPrivateUnitsWithoutSusUnknownTypesAndMissingCoordinates() {
        assertThat(CnesMapping.accepts(est(5, "CLINICA PRIVADA", "NAO", "PRIVADA", -8.05, -34.9, "03"))).isFalse();
        assertThat(CnesMapping.accepts(est(36, "CLINICA ESPECIALIZADA"))).isFalse();
        assertThat(CnesMapping.accepts(est(2, "USF SEM COORDENADA", "SIM", "MUNICIPAL", null, null, "03"))).isFalse();
        assertThat(CnesMapping.accepts(est(2, "USF NO MAR", "SIM", "MUNICIPAL", 0.0, 0.0, "03"))).isFalse();
    }

    @Test
    void formatsNameAddressHoursAndServices() {
        CnesEstablishment e = est(5, "US 119 CAPS INFANTIL DE RECIFE", "SIM", "ESTADUAL", -8.05, -34.9, "06");
        assertThat(CnesMapping.name(e)).isEqualTo("US 119 CAPS Infantil de Recife");
        assertThat(CnesMapping.address(e)).isEqualTo("Av Professor Moraes Rego, 1235 – Cidade Universitaria");
        assertThat(CnesMapping.openingHours(e)).contains("24 horas, todos os dias");
        assertThat(CnesMapping.services(e, HealthUnitType.HOSPITAL))
                .containsExactly("Atendimento 24 horas", "Internação", "Centro cirúrgico");
        assertThat(CnesMapping.cnes(396)).isEqualTo("0000396");
    }

    static CnesEstablishment at(int cnes, String district, double lat, double lng) {
        return new CnesEstablishment(cnes, "USF " + cnes, 2, "RUA", "1", district, null, null, lat, lng,
                "03", null, "SIM", "MUNICIPAL", false, false, false, false, 261160, null);
    }

    @Test
    void flagsGenericPointsSharedByManyDistrictsButNotARealDenseArea() {
        // Ponto genérico: seis bairros distantes gravados a poucos metros uns dos outros.
        var generic = java.util.stream.IntStream.range(0, 6)
                .mapToObj(i -> at(100 + i, "BAIRRO " + i, -8.0545 + i * 0.0001, -34.8810)).toList();
        // Centro denso de verdade: várias unidades perto, mas em só dois bairros.
        var dense = java.util.stream.IntStream.range(0, 8)
                .mapToObj(i -> at(200 + i, i % 2 == 0 ? "BOA VISTA" : "SOLEDADE", -8.0600 + i * 0.0002, -34.8950)).toList();
        var all = new java.util.ArrayList<CnesEstablishment>(generic);
        all.addAll(dense);

        assertThat(CnesMapping.approximateLocations(all)).containsExactlyInAnyOrder(100, 101, 102, 103, 104, 105);
    }

    @Test
    void ignoresShortPhones() {
        CnesEstablishment e = new CnesEstablishment(1, "UBS", 2, "RUA", "S/N", null, null, "0", -8.0, -34.9,
                "03", null, "SIM", "MUNICIPAL", false, false, false, false, 261160, null);
        assertThat(CnesMapping.phone(e)).isEmpty();
        assertThat(CnesMapping.address(e)).isEqualTo("Rua, s/n");
    }
}
