package br.vivamais.saude.modules.healthrecord.entity;

import jakarta.persistence.Column;
import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/** Observação clínica de profissional de saúde. */
@Entity
@Table(name = "health_clinical_notes")
@DiscriminatorValue("OBSERVACAO")
public class ClinicalNote extends HealthRecord {

    @Column(name = "content", columnDefinition = "text", nullable = false)
    private String content;

    protected ClinicalNote() {
    }

    public ClinicalNote(RecordInit init, String content) {
        super(RecordCategory.OBSERVACAO, init);
        this.content = content;
    }

    @Override
    protected void correctDetails(HealthRecord corrected) {
        ClinicalNote c = (ClinicalNote) corrected;
        this.content = c.content;
    }

    public String getContent() { return content; }
}
