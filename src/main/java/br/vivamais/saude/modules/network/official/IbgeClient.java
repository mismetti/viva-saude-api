package br.vivamais.saude.modules.network.official;

import java.util.Map;

/** API de serviços de dados do IBGE: malhas territoriais e nomes de municípios. */
public interface IbgeClient {

    /** Limites dos 27 estados (GeoJSON, qualidade mínima). */
    String statesGeoJson();

    /** Limites dos municípios de um estado (GeoJSON, qualidade mínima). */
    String municipalitiesGeoJson(int stateCode);

    /** Código IBGE (7 dígitos) → nome, para os municípios de um estado. */
    Map<Integer, String> municipalityNames(int stateCode);
}
