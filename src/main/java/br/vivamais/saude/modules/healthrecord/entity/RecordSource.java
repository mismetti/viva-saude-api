package br.vivamais.saude.modules.healthrecord.entity;

/** Origem do registro. Imutável: nada informado pelo paciente passa a parecer oficial. */
public enum RecordSource {
    PACIENTE("Informado pelo próprio paciente"),
    PROFISSIONAL_SAUDE("Registrado por profissional de saúde"),
    SISTEMA_EXTERNO("Importado de sistema externo"),
    UNIDADE_SAUDE("Registrado por unidade de saúde");

    private final String label;

    RecordSource(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
