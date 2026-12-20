package br.vivamais.saude.modules.healthrecord.entity;

import jakarta.persistence.Column;
import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

/** Metadados de um documento clínico. O arquivo fica no armazenamento de documentos (bucket do Cloud Storage em produção). */
@Entity
@Table(name = "health_documents")
@DiscriminatorValue("DOCUMENTO")
public class ClinicalDocument extends HealthRecord {

    @Enumerated(EnumType.STRING)
    @Column(name = "document_type", length = 20, nullable = false)
    private DocumentType type;

    @Column(name = "file_name", length = 160, nullable = false, updatable = false)
    private String fileName;

    @Column(name = "content_type", length = 60, nullable = false, updatable = false)
    private String contentType;

    @Column(name = "size_bytes", nullable = false, updatable = false)
    private long sizeBytes;

    @Column(name = "sha256", length = 64, nullable = false, updatable = false)
    private String sha256;

    protected ClinicalDocument() {
    }

    public ClinicalDocument(RecordInit init, DocumentType type, String fileName, String contentType,
                            long sizeBytes, String sha256) {
        super(RecordCategory.DOCUMENTO, init);
        this.type = type;
        this.fileName = fileName;
        this.contentType = contentType;
        this.sizeBytes = sizeBytes;
        this.sha256 = sha256;
    }

    @Override
    protected void correctDetails(HealthRecord corrected) {
        ClinicalDocument c = (ClinicalDocument) corrected;
        this.type = c.type;
    }

    public DocumentType getType() { return type; }
    public String getFileName() { return fileName; }
    public String getContentType() { return contentType; }
    public long getSizeBytes() { return sizeBytes; }
    public String getSha256() { return sha256; }
}
