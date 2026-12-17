package br.vivamais.saude.modules.patient.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

/** Complemento cadastral do paciente. Nome, nascimento, CPF, telefone e e-mail ficam na conta (users), sem duplicar. */
@Entity
@Table(name = "patient_profiles")
public class PatientProfile {

    @Id
    @Column(name = "user_id")
    private UUID userId;

    @Column(name = "cns", length = 15)
    private String cns;

    @Column(name = "address_street", length = 160)
    private String street;

    @Column(name = "address_number", length = 20)
    private String number;

    @Column(name = "address_complement", length = 80)
    private String complement;

    @Column(name = "address_district", length = 120)
    private String district;

    @Column(name = "address_city", length = 120)
    private String city;

    @Column(name = "address_state", length = 2)
    private String state;

    @Column(name = "address_zip", length = 8)
    private String zipCode;

    @Column(name = "emergency_contact_name", length = 160)
    private String emergencyName;

    @Column(name = "emergency_contact_relationship", length = 60)
    private String emergencyRelationship;

    @Column(name = "emergency_contact_phone", length = 13)
    private String emergencyPhone;

    @Column(name = "reference_unit_id")
    private UUID referenceUnitId;

    @Column(name = "updated_at", nullable = false, columnDefinition = "timestamptz")
    private Instant updatedAt;

    protected PatientProfile() {
    }

    public PatientProfile(UUID userId) {
        this.userId = userId;
    }

    public void update(String cns, UUID referenceUnitId, Instant now) {
        this.cns = cns;
        this.referenceUnitId = referenceUnitId;
        // Mesma precisão do banco (microssegundos): o valor devolvido serve de versão para o próximo salvamento.
        this.updatedAt = now.truncatedTo(ChronoUnit.MICROS);
    }

    public void updateAddress(String street, String number, String complement, String district, String city, String state,
                              String zipCode) {
        this.street = street;
        this.number = number;
        this.complement = complement;
        this.district = district;
        this.city = city;
        this.state = state;
        this.zipCode = zipCode;
    }

    public void updateEmergencyContact(String name, String relationship, String phone) {
        this.emergencyName = name;
        this.emergencyRelationship = relationship;
        this.emergencyPhone = phone;
    }

    public UUID getUserId() { return userId; }
    public String getCns() { return cns; }
    public String getStreet() { return street; }
    public String getNumber() { return number; }
    public String getComplement() { return complement; }
    public String getDistrict() { return district; }
    public String getCity() { return city; }
    public String getState() { return state; }
    public String getZipCode() { return zipCode; }
    public String getEmergencyName() { return emergencyName; }
    public String getEmergencyRelationship() { return emergencyRelationship; }
    public String getEmergencyPhone() { return emergencyPhone; }
    public UUID getReferenceUnitId() { return referenceUnitId; }
    public Instant getUpdatedAt() { return updatedAt; }
}
