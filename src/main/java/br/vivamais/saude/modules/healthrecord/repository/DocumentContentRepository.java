package br.vivamais.saude.modules.healthrecord.repository;

import br.vivamais.saude.modules.healthrecord.entity.DocumentContent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface DocumentContentRepository extends JpaRepository<DocumentContent, UUID> {
}
