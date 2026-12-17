package br.vivamais.saude.modules.network.official;

/** Município do IBGE: código de 7 dígitos, nome e UF. */
public record Municipality(int code, String name, String uf) {

    /** Código usado pelo CNES: os 6 primeiros dígitos (sem o verificador). */
    public int cnesCode() {
        return code / 10;
    }

    public BrazilianState state() {
        return BrazilianState.valueOf(uf);
    }
}
