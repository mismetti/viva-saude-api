package br.vivamais.saude.modules.healthrecord.dto;

import br.vivamais.saude.modules.healthrecord.entity.DatePrecision;
import br.vivamais.saude.modules.healthrecord.entity.MedicationKind;
import br.vivamais.saude.modules.healthrecord.entity.RecordCategory;
import br.vivamais.saude.modules.healthrecord.entity.RecordSource;
import br.vivamais.saude.modules.healthrecord.entity.RevisionType;
import br.vivamais.saude.modules.healthrecord.entity.VerificationStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Formato comum a todas as categorias: {@code record} (o que é e de onde veio) + {@code details} (campos da categoria). */
public final class HealthRecordDtos {

    private HealthRecordDtos() {
    }

    // ---- entrada -----------------------------------------------------------------------------

    @Schema(description = "Dados comuns de um novo registro. Responsável, data do registro e verificação são definidos pelo servidor.")
    public record NewRecord(
            @NotBlank(message = "Informe o título.") @Size(max = 200)
            @Schema(description = "Nome da condição, do agente da alergia, do medicamento, da vacina, do exame etc.", example = "Influenza") String title,
            @NotNull(message = "Informe a data do evento.")
            @Schema(description = "Quando aconteceu (não quando foi registrado). Não pode ser futura.") LocalDate eventDate,
            @Schema(description = "DIA (padrão), MES ou ANO, para quem não sabe a data exata.") DatePrecision eventDatePrecision,
            @Schema(description = """
                    Paciente: sempre PACIENTE (pode omitir). Profissional: PROFISSIONAL_SAUDE (padrão), UNIDADE_SAUDE (exige \
                    healthUnitId) ou PACIENTE (relato do paciente na consulta). SISTEMA_EXTERNO não é aceito pela API.""") RecordSource source,
            @Size(max = 160) @Schema(description = "De onde veio a informação", example = "Caderneta de vacinação em papel") String informationSource,
            @Schema(description = "Unidade onde aconteceu") UUID healthUnitId,
            @Schema(description = "Atendimento (do mesmo paciente) que originou o registro") UUID encounterId,
            @Size(max = 2000) String notes) {
    }

    public record HealthRecordRequest<D>(
            @NotNull(message = "Informe os dados do registro.") @Valid NewRecord record,
            @NotNull(message = "Informe os detalhes da categoria.") @Valid D details) {
    }

    @Schema(description = "Novos valores do registro. Substitui todos os campos: o que for omitido fica vazio. Origem, fonte e autor não mudam.")
    public record CorrectedRecord(
            @NotBlank(message = "Informe o título.") @Size(max = 200) String title,
            @NotNull(message = "Informe a data do evento.") LocalDate eventDate,
            DatePrecision eventDatePrecision,
            UUID healthUnitId,
            UUID encounterId,
            @Size(max = 2000) String notes) {
    }

    public record CorrectionRequest<D>(
            @NotNull(message = "Informe a versão que está sendo corrigida.")
            @Schema(description = "record.version da última consulta. Se o registro mudou depois, responde 409.") Long version,
            @NotBlank(message = "Informe o motivo da correção.") @Size(max = 500) @Schema(example = "Data digitada errada") String reason,
            @NotNull(message = "Informe os dados do registro.") @Valid CorrectedRecord record,
            @NotNull(message = "Informe os detalhes da categoria.") @Valid D details) {
    }

    public record DeletionRequest(
            @NotNull(message = "Informe a versão que está sendo excluída.") Long version,
            @NotBlank(message = "Informe o motivo da exclusão.") @Size(max = 500) @Schema(example = "Registro duplicado") String reason) {
    }

    public record VerificationRequest(@NotNull(message = "Informe a situação da verificação.") VerificationStatus status) {
    }

    @Schema(description = "Filtros opcionais, combinados com E")
    public record RecordFilter(
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) @Schema(description = "Evento a partir de (AAAA-MM-DD)") LocalDate from,
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) @Schema(description = "Evento até (AAAA-MM-DD)") LocalDate to,
            RecordSource source,
            VerificationStatus verification,
            UUID healthUnitId,
            @Schema(description = "Registros ligados a este atendimento") UUID encounterId,
            @Size(max = 100) @Schema(description = "Trecho do título") String q) {
    }

    // ---- saída -------------------------------------------------------------------------------

    @Schema(description = "Rastreabilidade: de onde veio, quem registrou e se foi conferido")
    public record Provenance(
            RecordSource source,
            @Schema(example = "Informado pelo próprio paciente") String sourceLabel,
            String informationSource,
            @Schema(description = "Identificador no sistema de origem, quando importado") String externalId,
            @Schema(description = "Responsável pelo registro, quando aplicável") String recordedBy,
            @Schema(description = "Só esta pessoa pode corrigir ou excluir") UUID recordedById,
            Instant recordedAt,
            VerificationStatus verificationStatus,
            String verifiedBy,
            Instant verifiedAt) {
    }

    public record RecordHeader(UUID id, RecordCategory category, String title, LocalDate eventDate,
                               DatePrecision eventDatePrecision, UUID healthUnitId, String healthUnitName, UUID encounterId,
                               Provenance provenance,
                               @Schema(description = "Envie de volta ao corrigir ou excluir") long version,
                               @Schema(description = "Última correção; ausente se nunca foi corrigido") Instant correctedAt) {
    }

    public record HealthRecordResponse<D>(
            RecordHeader record,
            @Schema(description = "Só na consulta individual") String notes,
            D details) {
    }

    @Schema(description = "Item do histórico completo, sem laudos, observações nem arquivos")
    public record TimelineItem(
            RecordHeader record,
            @Schema(description = "Só para medicamentos: prescrito, dispensado, administrado ou declarado pelo paciente") MedicationKind medicationKind) {
    }

    @Schema(description = "Mudança em um registro e como ele era antes dela")
    public record RevisionResponse(
            @Schema(description = "Versão que existia antes da mudança") long version,
            RevisionType change, Instant changedAt, String changedBy, String reason,
            @Schema(description = "Conteúdo anterior. Em verificação e exclusão, só o cabeçalho (record).") Map<String, Object> previous) {
    }

    public record DeletedRecordResponse(RecordHeader record, Instant deletedAt, String deletedBy, String reason) {
    }

    @Schema(description = "Página do prontuário")
    public record HistoryPage<T>(
            List<T> items, int page, int size, long totalElements, int totalPages,
            @Schema(description = "Aviso a exibir: ausência de registro não significa que o evento não ocorreu") String notice) {
    }
}
