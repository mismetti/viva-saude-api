package br.vivamais.saude.modules.healthrecord.entity;

import jakarta.persistence.Column;
import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

/** Consulta ou atendimento. */
@Entity
@Table(name = "health_encounters")
@DiscriminatorValue("ATENDIMENTO")
public class Encounter extends HealthRecord {

    @Enumerated(EnumType.STRING)
    @Column(name = "encounter_type", length = 20, nullable = false)
    private EncounterType type;

    @Column(name = "specialty", length = 120)
    private String specialty;

    @Column(name = "professional_name", length = 160)
    private String professionalName;

    @Column(name = "summary", columnDefinition = "text")
    private String summary;

    protected Encounter() {
    }

    public Encounter(RecordInit init, EncounterType type, String specialty, String professionalName,
                     String summary) {
        super(RecordCategory.ATENDIMENTO, init);
        this.type = type;
        this.specialty = specialty;
        this.professionalName = professionalName;
        this.summary = summary;
    }

    @Override
    protected void correctDetails(HealthRecord corrected) {
        Encounter c = (Encounter) corrected;
        this.type = c.type;
        this.specialty = c.specialty;
        this.professionalName = c.professionalName;
        this.summary = c.summary;
    }

    public EncounterType getType() { return type; }
    public String getSpecialty() { return specialty; }
    public String getProfessionalName() { return professionalName; }
    public String getSummary() { return summary; }
}
