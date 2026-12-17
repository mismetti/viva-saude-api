package br.vivamais.saude.modules.healthrecord.entity;

import jakarta.persistence.Column;
import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

/** Alergia. O título é o agente causador. */
@Entity
@Table(name = "health_allergies")
@DiscriminatorValue("ALERGIA")
public class Allergy extends HealthRecord {

    @Enumerated(EnumType.STRING)
    @Column(name = "allergen_type", length = 20, nullable = false)
    private AllergenType allergenType;

    @Enumerated(EnumType.STRING)
    @Column(name = "severity", length = 20, nullable = false)
    private AllergySeverity severity;

    @Column(name = "reaction", length = 500)
    private String reaction;

    protected Allergy() {
    }

    public Allergy(RecordInit init, AllergenType allergenType, AllergySeverity severity, String reaction) {
        super(RecordCategory.ALERGIA, init);
        this.allergenType = allergenType;
        this.severity = severity;
        this.reaction = reaction;
    }

    @Override
    protected void correctDetails(HealthRecord corrected) {
        Allergy c = (Allergy) corrected;
        this.allergenType = c.allergenType;
        this.severity = c.severity;
        this.reaction = c.reaction;
    }

    public AllergenType getAllergenType() { return allergenType; }
    public AllergySeverity getSeverity() { return severity; }
    public String getReaction() { return reaction; }
}
