package br.vivamais.saude.modules.healthrecord.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;
import org.springframework.data.domain.Persistable;

import java.util.UUID;

/** Conteúdo do arquivo, separado dos metadados para só ser lido no download. */
@Entity
@Immutable
@Table(name = "health_document_contents")
public class DocumentContent implements Persistable<UUID> {

    @Id
    @Column(name = "document_id")
    private UUID documentId;

    @Column(nullable = false, columnDefinition = "bytea")
    private byte[] content;

    protected DocumentContent() {
    }

    public DocumentContent(UUID documentId, byte[] content) {
        this.documentId = documentId;
        this.content = content;
    }

    @Override
    public UUID getId() { return documentId; }

    /** O conteúdo só é inserido, nunca regravado. */
    @Override
    public boolean isNew() { return true; }

    public byte[] getContent() { return content; }
}
