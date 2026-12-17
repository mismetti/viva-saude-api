package br.vivamais.saude.modules.healthrecord.entity;

import jakarta.persistence.Column;
import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/** Vacina recebida. A falta de um registro não significa que a vacina não foi tomada. */
@Entity
@Table(name = "health_vaccinations")
@DiscriminatorValue("VACINA")
public class VaccinationRecord extends HealthRecord {

    @Column(name = "dose", length = 60)
    private String dose;

    @Column(name = "lot", length = 60)
    private String lot;

    @Column(name = "manufacturer", length = 120)
    private String manufacturer;

    protected VaccinationRecord() {
    }

    public VaccinationRecord(RecordInit init, String dose, String lot, String manufacturer) {
        super(RecordCategory.VACINA, init);
        this.dose = dose;
        this.lot = lot;
        this.manufacturer = manufacturer;
    }

    @Override
    protected void correctDetails(HealthRecord corrected) {
        VaccinationRecord c = (VaccinationRecord) corrected;
        this.dose = c.dose;
        this.lot = c.lot;
        this.manufacturer = c.manufacturer;
    }

    public String getDose() { return dose; }
    public String getLot() { return lot; }
    public String getManufacturer() { return manufacturer; }
}
