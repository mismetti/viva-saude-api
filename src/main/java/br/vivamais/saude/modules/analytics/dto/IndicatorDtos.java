package br.vivamais.saude.modules.analytics.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public final class IndicatorDtos {

    private IndicatorDtos() {
    }

    @Schema(description = "Contagem agregada. Grupos menores que app.privacy.min-group-size saem com count nulo e suppressed=true.")
    public record CountItem(String group, Long count, boolean suppressed) {
    }

    @Schema(description = "Estatísticas de saúde anonimizadas e agregadas. Grupos com menos pessoas que minGroupSize saem ocultos.")
    public record HealthIndicatorsResponse(Period period, Filters filters, Summary summary, List<MonthlyPoint> monthly,
                                           List<CountItem> encountersByCategory, List<CountItem> encountersByType,
                                           List<CountItem> encountersBySpecialty, List<CountItem> encountersByMunicipality,
                                           List<CountItem> referralsByStatus, List<CountItem> referralsByPriority,
                                           List<CountItem> patientsByAgeBand, List<String> municipalities,
                                           int minGroupSize, Instant generatedAt) {
    }

    public record Period(LocalDate fromMonth, LocalDate toMonth, int months) {
    }

    public record Filters(String municipality, ServiceCategory category) {
    }

    @Schema(description = "Totais do período. referralConclusionRate é nulo quando algum dos dois números foi ocultado.")
    public record Summary(CountItem encounters, CountItem patientsAttended, CountItem referrals,
                          CountItem referralsConcluded, CountItem referralsOpen, Double referralConclusionRate) {
    }

    @Schema(description = "Mês no formato yyyy-MM")
    public record MonthlyPoint(String month, CountItem encounters, CountItem referrals) {
    }

    @Schema(description = "Categoria de serviço, derivada da especialidade e do tipo de unidade")
    public enum ServiceCategory { SAUDE_MENTAL, ATENCAO_BASICA, ESPECIALIDADES }

    @Schema(description = "Indicadores administrativos de contas (sem nenhum dado individual)")
    public record UserIndicatorsResponse(List<CountItem> activeUsersByRole, CountItem newAccountsLast30Days,
                                         int minGroupSize, Instant generatedAt) {
    }
}
