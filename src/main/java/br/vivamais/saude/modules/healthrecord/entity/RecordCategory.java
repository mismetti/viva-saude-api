package br.vivamais.saude.modules.healthrecord.entity;

/** Categorias do prontuário. */
public enum RecordCategory {
    CONDICAO("Condições de saúde e diagnósticos"),
    ALERGIA("Alergias"),
    MEDICAMENTO("Medicamentos"),
    VACINA("Vacinas"),
    EXAME("Exames"),
    ATENDIMENTO("Consultas e atendimentos"),
    PROCEDIMENTO("Procedimentos"),
    ENCAMINHAMENTO("Encaminhamentos"),
    DOCUMENTO("Documentos clínicos"),
    OBSERVACAO("Observações clínicas");

    private final String label;

    RecordCategory(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
