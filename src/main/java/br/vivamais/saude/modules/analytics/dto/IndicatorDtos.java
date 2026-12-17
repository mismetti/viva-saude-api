package br.vivamais.saude.modules.analytics.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.List;

public final class IndicatorDtos {

    private IndicatorDtos() {
    }

    @Schema(description = "Contagem agregada. Grupos menores que app.privacy.min-group-size saem com count nulo e suppressed=true.")
    public record CountItem(String group, Long count, boolean suppressed) {
    }

    @Schema(description = "Indicadores administrativos de contas (sem nenhum dado individual)")
    public record UserIndicatorsResponse(List<CountItem> activeUsersByRole, CountItem newAccountsLast30Days,
                                         int minGroupSize, Instant generatedAt) {
    }
}
