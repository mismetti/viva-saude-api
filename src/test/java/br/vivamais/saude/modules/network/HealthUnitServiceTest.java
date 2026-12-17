package br.vivamais.saude.modules.network;

import br.vivamais.saude.modules.network.dto.HealthUnitDtos.NearbyHealthUnitResponse;
import br.vivamais.saude.modules.network.entity.HealthUnit;
import br.vivamais.saude.modules.network.entity.HealthUnitType;
import br.vivamais.saude.modules.network.mapper.HealthUnitMapper;
import br.vivamais.saude.modules.network.official.CnesSyncService;
import br.vivamais.saude.modules.network.official.GeoService;
import br.vivamais.saude.modules.network.official.Municipality;
import br.vivamais.saude.modules.network.official.OfficialDataProperties;
import br.vivamais.saude.modules.network.repository.HealthUnitRepository;
import br.vivamais.saude.modules.network.repository.HealthUnitRepository.NearbyRow;
import br.vivamais.saude.modules.network.service.HealthUnitService;
import br.vivamais.saude.shared.exception.Exceptions.BusinessRuleException;
import br.vivamais.saude.shared.exception.Exceptions.NotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class HealthUnitServiceTest {

    @Mock HealthUnitRepository repository;
    @Mock GeoService geo;
    @Mock CnesSyncService cnes;
    HealthUnitService service;

    /** Sem a integração oficial: o comportamento de antes, com as unidades gravadas. */
    static final OfficialDataProperties OFFLINE = new OfficialDataProperties(false, "http://cnes", "http://ibge",
            Duration.ofDays(7), Duration.ofSeconds(5), 2, 3);

    @BeforeEach
    void setUp() {
        service = new HealthUnitService(repository, new HealthUnitMapper(), geo, cnes, OFFLINE, new NoTxManager());
    }

    /** Gerenciador de transação que não faz nada (o repositório é mock). */
    static class NoTxManager extends AbstractPlatformTransactionManager {
        @Override protected Object doGetTransaction() { return new Object(); }
        @Override protected void doBegin(Object transaction, TransactionDefinition definition) { }
        @Override protected void doCommit(DefaultTransactionStatus status) { }
        @Override protected void doRollback(DefaultTransactionStatus status) { }
    }

    static HealthUnit unit(String name, HealthUnitType type) {
        HealthUnit u = new HealthUnit(name, type, "Recife", "PE", "Rua A, 1", -8.05, -34.88);
        u.setId(UUID.randomUUID());
        u.getServices().add("Acolhimento");
        return u;
    }

    record Row(UUID getId, Double getDistanceMeters) implements NearbyRow {
    }

    static NearbyRow row(UUID id, double meters) {
        return new Row(id, meters);
    }

    @Test
    void findByIdReturnsMappedUnit() {
        HealthUnit caps = unit("CAPS II Jardim Esperança", HealthUnitType.CAPS);
        when(repository.findById(caps.getId())).thenReturn(Optional.of(caps));

        var r = service.findById(caps.getId());

        assertThat(r.name()).isEqualTo("CAPS II Jardim Esperança");
        assertThat(r.typeLabel()).isEqualTo("Centro de Atenção Psicossocial");
        assertThat(r.services()).containsExactly("Acolhimento");
    }

    @Test
    void findByIdMissingThrowsNotFound() {
        UUID id = UUID.randomUUID();
        when(repository.findById(id)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.findById(id)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void nearbyKeepsDatabaseDistanceOrder() {
        HealthUnit near = unit("UBS Vila Nova", HealthUnitType.UBS);
        HealthUnit far = unit("CAPS AD Travessia", HealthUnitType.CAPS_AD);
        when(repository.findNearby(-8.05, -34.88, 3000.0, null, true, HealthUnitService.NEARBY_LIMIT))
                .thenReturn(List.of(row(near.getId(), 12.4), row(far.getId(), 1896.6)));
        // findAllById pode devolver em qualquer ordem
        when(repository.findAllById(List.of(near.getId(), far.getId()))).thenReturn(List.of(far, near));

        List<NearbyHealthUnitResponse> r = service.nearby(-8.05, -34.88, 3, null, HealthUnitService.NEARBY_LIMIT).items();

        assertThat(r).extracting(x -> x.unit().name()).containsExactly("UBS Vila Nova", "CAPS AD Travessia");
        assertThat(r).extracting(NearbyHealthUnitResponse::distanceMeters).containsExactly(12L, 1897L);
    }

    @Test
    void nearbyPassesTypeFilterAsEnumName() {
        when(repository.findNearby(anyDouble(), anyDouble(), anyDouble(), eq("CAPS"), eq(true), anyInt())).thenReturn(List.of());
        assertThat(service.nearby(-8.05, -34.88, 5, HealthUnitType.CAPS, 10).items()).isEmpty();
        verifyNoInteractions(geo, cnes);
    }

    @ParameterizedTest
    @ValueSource(doubles = {0, -1, 50.1, 500})
    void nearbyRejectsInvalidRadius(double radiusKm) {
        assertThatThrownBy(() -> service.nearby(-8.05, -34.88, radiusKm, null, 10))
                .isInstanceOf(BusinessRuleException.class)
                .hasFieldOrPropertyWithValue("code", "INVALID_RADIUS");
        verifyNoInteractions(repository);
    }

    @Test
    void constructorRejectsInvalidCoordinates() {
        assertThatThrownBy(() -> new HealthUnit("X", HealthUnitType.UBS, "Recife", "pe", "Rua", 95, 0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(new HealthUnit("X", HealthUnitType.UBS, "Recife", "pe", "Rua", -8, -34).getState()).isEqualTo("PE");
    }

    @Test
    void nearbyWithNoResultsDoesNotQueryUnits() {
        when(repository.findNearby(anyDouble(), anyDouble(), anyDouble(), isNull(), anyBoolean(), anyInt())).thenReturn(List.of());
        assertThat(service.nearby(0, 0, 1, null, 10).items()).isEmpty();
    }

    @Test
    void withOfficialDataNearbySyncsSurroundingMunicipalitiesAndHidesDemoUnits() {
        OfficialDataProperties online = new OfficialDataProperties(true, "http://cnes", "http://ibge",
                Duration.ofDays(7), Duration.ofSeconds(5), 2, 3);
        service = new HealthUnitService(repository, new HealthUnitMapper(), geo, cnes, online, new NoTxManager());
        List<Municipality> around = List.of(new Municipality(2611606, "Recife", "PE"), new Municipality(2609600, "Olinda", "PE"));
        when(geo.municipalitiesNear(-8.05, -34.88, 5000.0, 3)).thenReturn(around);
        when(repository.findNearby(-8.05, -34.88, 5000.0, null, false, 50)).thenReturn(List.of());

        var r = service.nearby(-8.05, -34.88, 5, null, 50);

        verify(cnes).ensureFresh(around);
        assertThat(r.origin().name()).isEqualTo("Recife");
        assertThat(r.attribution()).contains("CNES");
    }
}
