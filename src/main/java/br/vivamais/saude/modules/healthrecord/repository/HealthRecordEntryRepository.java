package br.vivamais.saude.modules.healthrecord.repository;

import br.vivamais.saude.modules.healthrecord.entity.HealthRecordEntry;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Optional;
import java.util.UUID;

public interface HealthRecordEntryRepository extends JpaRepository<HealthRecordEntry, UUID>, JpaSpecificationExecutor<HealthRecordEntry> {

    Optional<HealthRecordEntry> findByIdAndPatientIdAndDeletedAtIsNull(UUID id, UUID patientId);

    /** Inclui excluídos: só para o histórico de alterações. */
    Optional<HealthRecordEntry> findByIdAndPatientId(UUID id, UUID patientId);

    Page<HealthRecordEntry> findByPatientIdAndDeletedAtIsNotNullOrderByDeletedAtDesc(UUID patientId, Pageable pageable);
}
