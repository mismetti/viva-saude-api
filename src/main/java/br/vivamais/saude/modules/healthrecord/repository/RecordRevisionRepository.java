package br.vivamais.saude.modules.healthrecord.repository;

import br.vivamais.saude.modules.healthrecord.entity.RecordRevision;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface RecordRevisionRepository extends JpaRepository<RecordRevision, UUID> {

    Page<RecordRevision> findByRecordIdOrderByVersionDesc(UUID recordId, Pageable pageable);
}
