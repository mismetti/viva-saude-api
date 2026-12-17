package br.vivamais.saude.modules.network.entity;

/** Tipos de unidade da rede pública. */
public enum HealthUnitType {
    UBS("Unidade Básica de Saúde"),
    CAPS("Centro de Atenção Psicossocial"),
    CAPS_AD("CAPS Álcool e Drogas"),
    CAPS_IJ("CAPS Infantojuvenil"),
    UPA("Unidade de Pronto Atendimento"),
    HOSPITAL("Hospital");

    private final String label;

    HealthUnitType(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
