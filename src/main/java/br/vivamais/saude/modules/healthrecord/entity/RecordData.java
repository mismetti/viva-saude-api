package br.vivamais.saude.modules.healthrecord.entity;

import jakarta.persistence.Column;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.Version;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Colunas de {@code health_records}: o que todo registro de saúde tem, qualquer que seja a categoria. */
@MappedSuperclass
public abstract class RecordData {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "patient_id", nullable = false, updatable = false)
    private UUID patientId;

    /** Escrita pelo discriminador da hierarquia {@link HealthRecord}. */
    @Enumerated(EnumType.STRING)
    @Column(name = "category", nullable = false, length = 20, insertable = false, updatable = false)
    private RecordCategory category;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(length = 2000)
    private String notes;

    @Column(name = "event_date", nullable = false)
    private LocalDate eventDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "event_date_precision", nullable = false, length = 5)
    private DatePrecision eventDatePrecision;

    @Column(name = "recorded_at", nullable = false, updatable = false, columnDefinition = "timestamptz")
    private Instant recordedAt;

    @Column(name = "recorded_by", updatable = false)
    private UUID recordedBy;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, updatable = false)
    private RecordSource source;

    @Column(name = "information_source", nullable = false, length = 160, updatable = false)
    private String informationSource;

    @Column(name = "external_id", length = 120, updatable = false)
    private String externalId;

    @Enumerated(EnumType.STRING)
    @Column(name = "verification_status", nullable = false, length = 20)
    private VerificationStatus verificationStatus;

    @Column(name = "verified_by")
    private UUID verifiedBy;

    @Column(name = "verified_at", columnDefinition = "timestamptz")
    private Instant verifiedAt;

    @Column(name = "health_unit_id")
    private UUID healthUnitId;

    @Column(name = "encounter_id")
    private UUID encounterId;

    /** Sobe a cada mudança; evita que duas pessoas sobrescrevam a alteração uma da outra. */
    @Version
    @Column(nullable = false)
    private long version;

    @Column(name = "corrected_at", columnDefinition = "timestamptz")
    private Instant correctedAt;

    @Column(name = "deleted_at", columnDefinition = "timestamptz")
    private Instant deletedAt;

    @Column(name = "deleted_by")
    private UUID deletedBy;

    @Column(name = "deletion_reason", length = 500)
    private String deletionReason;

    protected RecordData() {
    }

    protected RecordData(RecordCategory category, RecordInit init) {
        this.category = category;
        this.patientId = init.patientId();
        this.title = init.title();
        this.notes = init.notes();
        this.eventDate = init.eventDate();
        this.eventDatePrecision = init.eventDatePrecision();
        this.recordedAt = init.recordedAt();
        this.recordedBy = init.recordedBy();
        this.source = init.source();
        this.informationSource = init.informationSource();
        this.healthUnitId = init.healthUnitId();
        this.encounterId = init.encounterId();
        changeVerification(init.verificationStatus(), init.recordedBy(), init.recordedAt());
    }

    /** Conferir não muda a origem. */
    public void changeVerification(VerificationStatus status, UUID by, Instant now) {
        boolean verified = status == VerificationStatus.VERIFICADO;
        this.verificationStatus = status;
        this.verifiedBy = verified ? by : null;
        this.verifiedAt = verified ? now : null;
    }

    /** Copia só o que pode ser corrigido. Origem, autor e data do registro continuam os originais. */
    protected void correctCommon(RecordData corrected, UUID by, Instant now) {
        this.title = corrected.title;
        this.notes = corrected.notes;
        this.eventDate = corrected.eventDate;
        this.eventDatePrecision = corrected.eventDatePrecision;
        this.healthUnitId = corrected.healthUnitId;
        this.encounterId = corrected.encounterId;
        this.correctedAt = now;
        changeVerification(corrected.verificationStatus, by, now);
    }

    /** Exclusão lógica: sai das consultas, mas permanece no banco com autor, data e motivo. */
    public void delete(UUID by, Instant now, String reason) {
        this.deletedBy = by;
        this.deletedAt = now;
        this.deletionReason = reason;
    }

    public UUID getId() { return id; }
    public UUID getPatientId() { return patientId; }
    public RecordCategory getCategory() { return category; }
    public String getTitle() { return title; }
    public String getNotes() { return notes; }
    public LocalDate getEventDate() { return eventDate; }
    public DatePrecision getEventDatePrecision() { return eventDatePrecision; }
    public Instant getRecordedAt() { return recordedAt; }
    public UUID getRecordedBy() { return recordedBy; }
    public RecordSource getSource() { return source; }
    public String getInformationSource() { return informationSource; }
    public String getExternalId() { return externalId; }
    public VerificationStatus getVerificationStatus() { return verificationStatus; }
    public UUID getVerifiedBy() { return verifiedBy; }
    public Instant getVerifiedAt() { return verifiedAt; }
    public UUID getHealthUnitId() { return healthUnitId; }
    public UUID getEncounterId() { return encounterId; }
    public long getVersion() { return version; }
    public Instant getCorrectedAt() { return correctedAt; }
    public Instant getDeletedAt() { return deletedAt; }
    public UUID getDeletedBy() { return deletedBy; }
    public String getDeletionReason() { return deletionReason; }

    @Override
    public String toString() {
        // Sem título nem conteúdo: dado de saúde não vai para o log.
        return getClass().getSimpleName() + "[id=" + id + "]";
    }
}
