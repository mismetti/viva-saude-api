package br.vivamais.saude.modules.healthrecord.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.ColumnTransformer;
import org.hibernate.annotations.Immutable;

import java.time.Instant;
import java.util.UUID;

/** Versão anterior de um registro e o motivo da mudança. Somente inserção, na aplicação e no banco. */
@Entity
@Immutable
@Table(name = "health_record_revisions")
public class RecordRevision {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "record_id", nullable = false)
    private UUID recordId;

    @Column(nullable = false)
    private long version;

    @Enumerated(EnumType.STRING)
    @Column(name = "change_type", nullable = false, length = 20)
    private RevisionType type;

    @Column(name = "changed_at", nullable = false, columnDefinition = "timestamptz")
    private Instant changedAt;

    @Column(name = "changed_by", nullable = false)
    private UUID changedBy;

    @Column(length = 500)
    private String reason;

    /** JSON já serializado; o banco converte para jsonb na escrita. */
    @Column(nullable = false, columnDefinition = "jsonb")
    @ColumnTransformer(write = "?::jsonb")
    private String previous;

    protected RecordRevision() {
    }

    public RecordRevision(RecordData record, RevisionType type, UUID changedBy, Instant changedAt, String reason, String previous) {
        this.recordId = record.getId();
        this.version = record.getVersion();
        this.type = type;
        this.changedBy = changedBy;
        this.changedAt = changedAt;
        this.reason = reason;
        this.previous = previous;
    }

    public long getVersion() { return version; }
    public RevisionType getType() { return type; }
    public Instant getChangedAt() { return changedAt; }
    public UUID getChangedBy() { return changedBy; }
    public String getReason() { return reason; }
    public String getPrevious() { return previous; }
}
