package br.vivamais.saude.modules.patient.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/** Autorização para um profissional acessar dados de um paciente no atendimento. */
@Entity
@Table(name = "care_access_grants")
public class CareAccessGrant {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "patient_id", nullable = false)
    private UUID patientId;

    @Column(name = "professional_id", nullable = false)
    private UUID professionalId;

    @Column(nullable = false, length = 200)
    private String reason;

    @Column(name = "granted_by")
    private UUID grantedBy;

    @Column(name = "granted_at", nullable = false, columnDefinition = "timestamptz")
    private Instant grantedAt;

    @Column(name = "expires_at", columnDefinition = "timestamptz")
    private Instant expiresAt;

    @Column(name = "revoked_at", columnDefinition = "timestamptz")
    private Instant revokedAt;

    @Column(name = "revoked_by")
    private UUID revokedBy;

    protected CareAccessGrant() {
    }

    public CareAccessGrant(UUID patientId, UUID professionalId, String reason, UUID grantedBy, Instant now,
                           Instant expiresAt) {
        this.patientId = patientId;
        this.professionalId = professionalId;
        this.reason = reason;
        this.grantedBy = grantedBy;
        this.grantedAt = now;
        this.expiresAt = expiresAt;
    }

    public boolean isActive(Instant now) {
        return revokedAt == null && (expiresAt == null || expiresAt.isAfter(now));
    }

    public void revoke(UUID by, Instant now) {
        if (revokedAt == null) {
            this.revokedAt = now;
            this.revokedBy = by;
        }
    }

    public UUID getId() { return id; }
    public UUID getPatientId() { return patientId; }
    public UUID getProfessionalId() { return professionalId; }
    public String getReason() { return reason; }
    public Instant getGrantedAt() { return grantedAt; }
    public Instant getExpiresAt() { return expiresAt; }
    public Instant getRevokedAt() { return revokedAt; }
}
