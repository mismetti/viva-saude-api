package br.vivamais.saude.modules.healthrecord.entity;

import jakarta.persistence.Column;
import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/** Procedimento médico realizado. */
@Entity
@Table(name = "health_procedures")
@DiscriminatorValue("PROCEDIMENTO")
public class MedicalProcedure extends HealthRecord {

    @Column(name = "sigtap_code", length = 10)
    private String sigtapCode;

    @Column(name = "professional_name", length = 160)
    private String professionalName;

    @Column(name = "outcome", length = 1000)
    private String outcome;

    protected MedicalProcedure() {
    }

    public MedicalProcedure(RecordInit init, String sigtapCode, String professionalName, String outcome) {
        super(RecordCategory.PROCEDIMENTO, init);
        this.sigtapCode = sigtapCode;
        this.professionalName = professionalName;
        this.outcome = outcome;
    }

    @Override
    protected void correctDetails(HealthRecord corrected) {
        MedicalProcedure c = (MedicalProcedure) corrected;
        this.sigtapCode = c.sigtapCode;
        this.professionalName = c.professionalName;
        this.outcome = c.outcome;
    }

    public String getSigtapCode() { return sigtapCode; }
    public String getProfessionalName() { return professionalName; }
    public String getOutcome() { return outcome; }
}
