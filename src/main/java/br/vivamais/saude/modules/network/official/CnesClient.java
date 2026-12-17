package br.vivamais.saude.modules.network.official;

import java.util.List;

/** API de dados abertos do Ministério da Saúde: estabelecimentos do CNES. */
public interface CnesClient {

    /** Tamanho máximo de página aceito pela API do CNES. */
    int PAGE_SIZE = 20;

    /**
     * Uma página de estabelecimentos ativos de um tipo num município.
     *
     * @param municipalityCode6 código IBGE do município sem o dígito verificador (6 dígitos)
     * @param offset            quantos registros pular
     */
    List<CnesEstablishment> establishments(int municipalityCode6, int typeCode, int offset);
}
