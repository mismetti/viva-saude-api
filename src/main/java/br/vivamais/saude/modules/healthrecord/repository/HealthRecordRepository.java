package br.vivamais.saude.modules.healthrecord.repository;

import br.vivamais.saude.modules.healthrecord.entity.HealthRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.repository.NoRepositoryBean;

import java.util.Optional;
import java.util.UUID;

/** Base dos repositórios de categoria. A busca por id sempre inclui o paciente e ignora excluídos. */
@NoRepositoryBean
public interface HealthRecordRepository<E extends HealthRecord> extends JpaRepository<E, UUID>, JpaSpecificationExecutor<E> {

    Optional<E> findByIdAndPatientIdAndDeletedAtIsNull(UUID id, UUID patientId);

    boolean existsByIdAndPatientIdAndDeletedAtIsNull(UUID id, UUID patientId);
}
