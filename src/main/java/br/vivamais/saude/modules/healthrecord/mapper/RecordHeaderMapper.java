package br.vivamais.saude.modules.healthrecord.mapper;

import br.vivamais.saude.modules.healthrecord.dto.HealthRecordDtos.Provenance;
import br.vivamais.saude.modules.healthrecord.dto.HealthRecordDtos.RecordHeader;
import br.vivamais.saude.modules.healthrecord.entity.RecordData;
import br.vivamais.saude.modules.network.entity.HealthUnit;
import br.vivamais.saude.modules.network.repository.HealthUnitRepository;
import br.vivamais.saude.modules.patient.service.PatientDirectory;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Monta o cabeçalho com a procedência. Nomes de pessoas e unidades são buscados uma vez por página. */
@Component
public class RecordHeaderMapper {

    private final PatientDirectory directory;
    private final HealthUnitRepository healthUnits;

    public RecordHeaderMapper(PatientDirectory directory, HealthUnitRepository healthUnits) {
        this.directory = directory;
        this.healthUnits = healthUnits;
    }

    public RecordHeader toHeader(RecordData record) {
        return toHeaders(List.of(record)).get(record.getId());
    }

    public Map<UUID, RecordHeader> toHeaders(Collection<? extends RecordData> records) {
        Map<UUID, String> people = directory.names(ids(records.stream()
                .flatMap(r -> Stream.of(r.getRecordedBy(), r.getVerifiedBy()))));
        Map<UUID, String> units = healthUnits.findAllById(ids(records.stream().map(RecordData::getHealthUnitId))).stream()
                .collect(Collectors.toMap(HealthUnit::getId, HealthUnit::getName));
        return records.stream().collect(Collectors.toMap(RecordData::getId, r -> toHeader(r, people, units)));
    }

    private static Set<UUID> ids(Stream<UUID> stream) {
        return stream.filter(Objects::nonNull).collect(Collectors.toSet());
    }

    private static RecordHeader toHeader(RecordData r, Map<UUID, String> people, Map<UUID, String> units) {
        Provenance provenance = new Provenance(r.getSource(), r.getSource().label(), r.getInformationSource(), r.getExternalId(),
                name(people, r.getRecordedBy()), r.getRecordedBy(), r.getRecordedAt(), r.getVerificationStatus(),
                name(people, r.getVerifiedBy()), r.getVerifiedAt());
        return new RecordHeader(r.getId(), r.getCategory(), r.getTitle(), r.getEventDate(), r.getEventDatePrecision(),
                r.getHealthUnitId(), name(units, r.getHealthUnitId()), r.getEncounterId(), provenance,
                r.getVersion(), r.getCorrectedAt());
    }

    private static String name(Map<UUID, String> names, UUID id) {
        return id == null ? null : names.get(id);
    }
}
