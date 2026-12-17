package br.vivamais.saude.modules.network.official;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

/**
 * Integração com as fontes oficiais da Rede SUS ({@code app.official-data.*}).
 *
 * @param enabled              liga a busca no CNES e no IBGE. Desligada, só aparecem as unidades já gravadas
 * @param cnesBaseUrl          API de dados abertos do Ministério da Saúde
 * @param ibgeBaseUrl          API de serviços de dados do IBGE (malhas e localidades)
 * @param refreshAfter         depois desse tempo, o município é sincronizado de novo com o CNES
 * @param timeout              tempo máximo de cada chamada externa
 * @param maxConcurrentCalls   chamadas simultâneas ao CNES, para não sobrecarregar o serviço público
 * @param nearbyMunicipalities municípios vizinhos sincronizados numa busca por proximidade
 */
@Validated
@ConfigurationProperties(prefix = "app.official-data")
public record OfficialDataProperties(
        boolean enabled,
        @NotBlank String cnesBaseUrl,
        @NotBlank String ibgeBaseUrl,
        @NotNull Duration refreshAfter,
        @NotNull Duration timeout,
        @Min(1) @Max(16) int maxConcurrentCalls,
        @Min(1) @Max(20) int nearbyMunicipalities) {
}
