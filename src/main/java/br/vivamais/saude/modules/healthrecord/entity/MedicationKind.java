package br.vivamais.saude.modules.healthrecord.entity;

/**
 * O que de fato aconteceu com o medicamento. São fatos distintos e um nunca é deduzido do outro:
 * uma receita não prova que houve retirada, e uma retirada não prova que houve uso.
 */
public enum MedicationKind {
    /** Indicado por um profissional em prescrição. */
    PRESCRITO,
    /** Entregue ao paciente por farmácia ou unidade. */
    DISPENSADO,
    /** Aplicado ou dado ao paciente por um profissional. */
    ADMINISTRADO,
    /** Contado pelo próprio paciente, sem comprovação. */
    DECLARADO_PACIENTE
}
