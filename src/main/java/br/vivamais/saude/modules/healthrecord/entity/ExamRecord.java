package br.vivamais.saude.modules.healthrecord.entity;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;

import java.util.ArrayList;
import java.util.List;

/** Exame realizado. */
@Entity
@Table(name = "health_exams")
@DiscriminatorValue("EXAME")
public class ExamRecord extends HealthRecord {

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 20, nullable = false)
    private ExamStatus status;

    @Column(name = "laboratory", length = 160)
    private String laboratory;

    @Column(name = "report", columnDefinition = "text")
    private String report;

    @ElementCollection
    @CollectionTable(name = "health_exam_parameters", joinColumns = @JoinColumn(name = "exam_id"))
    @OrderColumn(name = "position")
    private List<ExamParameter> parameters = new ArrayList<>();

    protected ExamRecord() {
    }

    public ExamRecord(RecordInit init, ExamStatus status, String laboratory, String report,
                      List<ExamParameter> parameters) {
        super(RecordCategory.EXAME, init);
        this.status = status;
        this.laboratory = laboratory;
        this.report = report;
        this.parameters = new ArrayList<>(parameters);
    }

    @Override
    protected void correctDetails(HealthRecord corrected) {
        ExamRecord c = (ExamRecord) corrected;
        this.status = c.status;
        this.laboratory = c.laboratory;
        this.report = c.report;
        this.parameters.clear();
        this.parameters.addAll(c.parameters);
    }

    public ExamStatus getStatus() { return status; }
    public String getLaboratory() { return laboratory; }
    public String getReport() { return report; }
    public List<ExamParameter> getParameters() { return parameters; }
}
