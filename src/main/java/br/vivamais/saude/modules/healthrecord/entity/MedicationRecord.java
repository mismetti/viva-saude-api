package br.vivamais.saude.modules.healthrecord.entity;

import jakarta.persistence.Column;
import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import java.time.LocalDate;
import java.util.UUID;

/** Fato sobre um medicamento; veja {@link MedicationKind}. */
@Entity
@Table(name = "health_medications")
@DiscriminatorValue("MEDICAMENTO")
public class MedicationRecord extends HealthRecord {

    @Enumerated(EnumType.STRING)
    @Column(name = "kind", length = 20, nullable = false, updatable = false)
    private MedicationKind kind;

    @Column(name = "dosage", length = 120)
    private String dosage;

    @Column(name = "frequency", length = 120)
    private String frequency;

    @Column(name = "route", length = 60)
    private String route;

    @Column(name = "start_date")
    private LocalDate startDate;

    @Column(name = "end_date")
    private LocalDate endDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "use_status", length = 20)
    private MedicationUseStatus useStatus;

    @Column(name = "prescriber_name", length = 160)
    private String prescriberName;

    @Column(name = "quantity_dispensed", length = 60)
    private String quantityDispensed;

    @Column(name = "prescription_id")
    private UUID prescriptionId;

    protected MedicationRecord() {
    }

    public MedicationRecord(RecordInit init, MedicationKind kind, String dosage, String frequency, String route,
                            LocalDate startDate, LocalDate endDate, MedicationUseStatus useStatus,
                            String prescriberName, String quantityDispensed, UUID prescriptionId) {
        super(RecordCategory.MEDICAMENTO, init);
        this.kind = kind;
        this.dosage = dosage;
        this.frequency = frequency;
        this.route = route;
        this.startDate = startDate;
        this.endDate = endDate;
        this.useStatus = useStatus;
        this.prescriberName = prescriberName;
        this.quantityDispensed = quantityDispensed;
        this.prescriptionId = prescriptionId;
    }

    @Override
    protected void correctDetails(HealthRecord corrected) {
        MedicationRecord c = (MedicationRecord) corrected;
        this.dosage = c.dosage;
        this.frequency = c.frequency;
        this.route = c.route;
        this.startDate = c.startDate;
        this.endDate = c.endDate;
        this.useStatus = c.useStatus;
        this.prescriberName = c.prescriberName;
        this.quantityDispensed = c.quantityDispensed;
        this.prescriptionId = c.prescriptionId;
    }

    public MedicationKind getKind() { return kind; }
    public String getDosage() { return dosage; }
    public String getFrequency() { return frequency; }
    public String getRoute() { return route; }
    public LocalDate getStartDate() { return startDate; }
    public LocalDate getEndDate() { return endDate; }
    public MedicationUseStatus getUseStatus() { return useStatus; }
    public String getPrescriberName() { return prescriberName; }
    public String getQuantityDispensed() { return quantityDispensed; }
    public UUID getPrescriptionId() { return prescriptionId; }
}
