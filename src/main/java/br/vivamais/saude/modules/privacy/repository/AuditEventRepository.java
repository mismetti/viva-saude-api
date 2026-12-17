package br.vivamais.saude.modules.privacy.repository;

import br.vivamais.saude.modules.privacy.entity.AuditEvent;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface AuditEventRepository extends JpaRepository<AuditEvent, UUID> {

    Page<AuditEvent> findBySubjectUserIdOrderByOccurredAtDesc(UUID subjectUserId, Pageable pageable);
}
