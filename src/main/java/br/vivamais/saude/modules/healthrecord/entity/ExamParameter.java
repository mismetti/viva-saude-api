package br.vivamais.saude.modules.healthrecord.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

/** Parâmetro medido em um exame. Guardado como veio do laudo, sem interpretação automática. */
@Embeddable
public record ExamParameter(
        @Column(name = "name", nullable = false, length = 120) String name,
        @Column(name = "result_value", nullable = false, length = 120) String value,
        @Column(name = "unit", length = 40) String unit,
        @Column(name = "reference_range", length = 120) String referenceRange) {
}
