package br.vivamais.saude.modules.healthrecord.entity;

import jakarta.persistence.Column;
import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import java.time.LocalDate;

/** Condição de saúde ou diagnóstico. */
@Entity
@Table(name = "health_conditions")
@DiscriminatorValue("CONDICAO")
public class HealthCondition extends HealthRecord {

    @Enumerated(EnumType.STRING)
    @Column(name = "kind", length = 20, nullable = false)
    private ConditionKind kind;

    @Column(name = "cid10", length = 6)
    private String cid10;

    @Enumerated(EnumType.STRING)
    @Column(name = "clinical_status", length = 20, nullable = false)
    private ClinicalStatus clinicalStatus;

    @Column(name = "resolved_on")
    private LocalDate resolvedOn;

    protected HealthCondition() {
    }

    public HealthCondition(RecordInit init, ConditionKind kind, String cid10, ClinicalStatus clinicalStatus,
                           LocalDate resolvedOn) {
        super(RecordCategory.CONDICAO, init);
        this.kind = kind;
        this.cid10 = cid10;
        this.clinicalStatus = clinicalStatus;
        this.resolvedOn = resolvedOn;
    }

    @Override
    protected void correctDetails(HealthRecord corrected) {
        HealthCondition c = (HealthCondition) corrected;
        this.kind = c.kind;
        this.cid10 = c.cid10;
        this.clinicalStatus = c.clinicalStatus;
        this.resolvedOn = c.resolvedOn;
    }

    public ConditionKind getKind() { return kind; }
    public String getCid10() { return cid10; }
    public ClinicalStatus getClinicalStatus() { return clinicalStatus; }
    public LocalDate getResolvedOn() { return resolvedOn; }
}
