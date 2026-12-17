package br.vivamais.saude.modules.healthrecord.entity;

import jakarta.persistence.Column;
import jakarta.persistence.DiscriminatorColumn;
import jakarta.persistence.Entity;
import jakarta.persistence.Inheritance;
import jakarta.persistence.InheritanceType;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/** Raiz das categorias do prontuário: uma tabela comum ({@code health_records}) e uma por categoria. */
@Entity
@Table(name = "health_records")
@Inheritance(strategy = InheritanceType.JOINED)
@DiscriminatorColumn(name = "category", length = 20)
public abstract class HealthRecord extends RecordData {

    protected HealthRecord() {
    }

    protected HealthRecord(RecordCategory category, RecordInit init) {
        super(category, init);
    }

    /** @param corrected registro da mesma categoria, já validado, com os valores novos */
    public void correct(HealthRecord corrected, UUID by, Instant now) {
        correctCommon(corrected, by, now);
        correctDetails(corrected);
    }

    protected abstract void correctDetails(HealthRecord corrected);
}
