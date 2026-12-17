package br.vivamais.saude.modules.healthrecord.entity;

import jakarta.persistence.Column;
import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import java.util.UUID;

/** Encaminhamento para outro serviço. */
@Entity
@Table(name = "health_referrals")
@DiscriminatorValue("ENCAMINHAMENTO")
public class Referral extends HealthRecord {

    @Column(name = "specialty", length = 120, nullable = false)
    private String specialty;

    @Enumerated(EnumType.STRING)
    @Column(name = "priority", length = 20, nullable = false)
    private ReferralPriority priority;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 20, nullable = false)
    private ReferralStatus status;

    @Column(name = "reason", length = 1000)
    private String reason;

    @Column(name = "destination_unit_id")
    private UUID destinationUnitId;

    protected Referral() {
    }

    public Referral(RecordInit init, String specialty, ReferralPriority priority, ReferralStatus status,
                    String reason, UUID destinationUnitId) {
        super(RecordCategory.ENCAMINHAMENTO, init);
        this.specialty = specialty;
        this.priority = priority;
        this.status = status;
        this.reason = reason;
        this.destinationUnitId = destinationUnitId;
    }

    @Override
    protected void correctDetails(HealthRecord corrected) {
        Referral c = (Referral) corrected;
        this.specialty = c.specialty;
        this.priority = c.priority;
        this.status = c.status;
        this.reason = c.reason;
        this.destinationUnitId = c.destinationUnitId;
    }

    public String getSpecialty() { return specialty; }
    public ReferralPriority getPriority() { return priority; }
    public ReferralStatus getStatus() { return status; }
    public String getReason() { return reason; }
    public UUID getDestinationUnitId() { return destinationUnitId; }
}
