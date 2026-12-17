package br.vivamais.saude.modules.network.entity;

import br.vivamais.saude.shared.persistence.BaseEntity;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import org.hibernate.annotations.BatchSize;

import java.time.LocalDate;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * Unidade de saúde. A coluna PostGIS {@code location} é mantida por gatilho no banco
 * a partir de latitude/longitude e não é mapeada aqui (consultas espaciais são nativas).
 */
@Entity
@Table(name = "health_units")
public class HealthUnit extends BaseEntity {

    @Column(length = 7, unique = true)
    private String cnes;

    @Column(nullable = false, length = 160)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "unit_type", nullable = false, length = 20)
    private HealthUnitType type;

    @Column(nullable = false, length = 120)
    private String municipality;

    @Column(nullable = false, length = 2)
    private String state;

    @Column(nullable = false)
    private String address;

    @Column(length = 30)
    private String phone;

    @Column(name = "opening_hours", length = 120)
    private String openingHours;

    @Column(nullable = false)
    private double latitude;

    @Column(nullable = false)
    private double longitude;

    @Column(nullable = false)
    private boolean active = true;

    /** Gravados pela sincronização com o CNES (SQL direto); aqui só leitura. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private HealthUnitSource source = HealthUnitSource.DEMONSTRACAO;

    @Column(name = "municipality_code")
    private Integer municipalityCode;

    @Column(name = "source_updated_on")
    private LocalDate sourceUpdatedOn;

    @Column(name = "location_approximate", nullable = false)
    private boolean locationApproximate;

    @ElementCollection
    @CollectionTable(name = "health_unit_services", joinColumns = @JoinColumn(name = "health_unit_id"))
    @Column(name = "service", length = 120, nullable = false)
    @OrderBy
    @BatchSize(size = 50)
    private Set<String> services = new LinkedHashSet<>();

    protected HealthUnit() {
    }

    public HealthUnit(String name, HealthUnitType type, String municipality, String state, String address,
                      double latitude, double longitude) {
        // Prólogo (Java 25): rejeita coordenadas inválidas antes mesmo de construir a entidade base.
        if (latitude < -90 || latitude > 90 || longitude < -180 || longitude > 180) {
            throw new IllegalArgumentException("Coordenadas fora do intervalo válido.");
        }
        this.state = Objects.requireNonNull(state, "state").toUpperCase(Locale.ROOT);
        super();
        this.name = name;
        this.type = type;
        this.municipality = municipality;
        this.address = address;
        this.latitude = latitude;
        this.longitude = longitude;
    }

    public String getCnes() { return cnes; }
    public String getName() { return name; }
    public HealthUnitType getType() { return type; }
    public String getMunicipality() { return municipality; }
    public String getState() { return state; }
    public String getAddress() { return address; }
    public String getPhone() { return phone; }
    public String getOpeningHours() { return openingHours; }
    public double getLatitude() { return latitude; }
    public double getLongitude() { return longitude; }
    public boolean isActive() { return active; }
    public HealthUnitSource getSource() { return source; }
    public Integer getMunicipalityCode() { return municipalityCode; }
    public LocalDate getSourceUpdatedOn() { return sourceUpdatedOn; }
    public boolean isLocationApproximate() { return locationApproximate; }
    public Set<String> getServices() { return services; }

    public void setPhone(String phone) { this.phone = phone; }
    public void setOpeningHours(String openingHours) { this.openingHours = openingHours; }
}
