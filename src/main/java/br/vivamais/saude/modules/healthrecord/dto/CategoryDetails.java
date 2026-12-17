package br.vivamais.saude.modules.healthrecord.dto;

import br.vivamais.saude.modules.healthrecord.entity.AllergenType;
import br.vivamais.saude.modules.healthrecord.entity.AllergySeverity;
import br.vivamais.saude.modules.healthrecord.entity.ClinicalStatus;
import br.vivamais.saude.modules.healthrecord.entity.ConditionKind;
import br.vivamais.saude.modules.healthrecord.entity.DocumentType;
import br.vivamais.saude.modules.healthrecord.entity.EncounterType;
import br.vivamais.saude.modules.healthrecord.entity.ExamStatus;
import br.vivamais.saude.modules.healthrecord.entity.MedicationKind;
import br.vivamais.saude.modules.healthrecord.entity.MedicationUseStatus;
import br.vivamais.saude.modules.healthrecord.entity.ReferralPriority;
import br.vivamais.saude.modules.healthrecord.entity.ReferralStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Campos específicos de cada categoria, usados na entrada e na saída. Textos longos (laudo, resumo, observação)
 * só voltam na consulta individual.
 */
public final class CategoryDetails {

    private CategoryDetails() {
    }

    public record ConditionDetails(
            @NotNull(message = "Informe se é condição ou diagnóstico.")
            @Schema(description = "DIAGNOSTICO só é aceito de profissional ou unidade de saúde") ConditionKind kind,
            @Pattern(regexp = "[A-Z][0-9]{2}(\\.?[0-9])?", message = "CID-10 inválido.") @Schema(example = "I10") String cid10,
            @NotNull(message = "Informe a situação clínica.") ClinicalStatus clinicalStatus,
            LocalDate resolvedOn) {
    }

    public record AllergyDetails(
            @NotNull(message = "Informe o tipo de agente.") AllergenType allergenType,
            @Schema(description = "Padrão: NAO_INFORMADA") AllergySeverity severity,
            @Size(max = 500) String reaction) {
    }

    public record MedicationDetails(
            @Schema(description = "Obrigatório para profissional. Registro do paciente é sempre DECLARADO_PACIENTE (pode omitir).") MedicationKind kind,
            @Size(max = 120) @Schema(example = "50 mg") String dosage,
            @Size(max = 120) @Schema(example = "1 vez ao dia") String frequency,
            @Size(max = 60) @Schema(example = "Oral") String route,
            LocalDate startDate,
            LocalDate endDate,
            @Schema(description = "Só para prescrito ou declarado. Padrão: NAO_INFORMADO, ou FINALIZADO se a data final já passou.") MedicationUseStatus useStatus,
            @Size(max = 160) String prescriberName,
            @Size(max = 60) @Schema(description = "Só para dispensado", example = "30 comprimidos") String quantityDispensed,
            @Schema(description = "Só para dispensado ou administrado: a prescrição de origem") UUID prescriptionId) {
    }

    public record VaccinationDetails(
            @Size(max = 60) @Schema(example = "2ª dose") String dose,
            @Size(max = 60) String lot,
            @Size(max = 120) String manufacturer) {
    }

    public record ExamParameterDto(
            @NotBlank(message = "Informe o parâmetro.") @Size(max = 120) String name,
            @NotBlank(message = "Informe o valor.") @Size(max = 120) String value,
            @Size(max = 40) String unit,
            @Size(max = 120) String referenceRange) {
    }

    public record ExamDetails(
            @NotNull(message = "Informe a situação do exame.") ExamStatus status,
            @Size(max = 160) String laboratory,
            @Size(max = 20000) @Schema(description = "Só na consulta individual") String report,
            @Size(max = 200) @Schema(description = "Só na consulta individual") List<@Valid @NotNull ExamParameterDto> parameters) {
    }

    public record EncounterDetails(
            @NotNull(message = "Informe o tipo de atendimento.") EncounterType type,
            @Size(max = 120) String specialty,
            @Size(max = 160) String professionalName,
            @Size(max = 20000) @Schema(description = "Só na consulta individual") String summary) {
    }

    public record ProcedureDetails(
            @Pattern(regexp = "[0-9]{10}", message = "O código SIGTAP tem 10 dígitos.") String sigtapCode,
            @Size(max = 160) String professionalName,
            @Size(max = 1000) String outcome) {
    }

    public record ReferralDetails(
            @NotBlank(message = "Informe a especialidade.") @Size(max = 120) String specialty,
            @NotNull(message = "Informe a prioridade.") ReferralPriority priority,
            @NotNull(message = "Informe a situação.") ReferralStatus status,
            @Size(max = 1000) String reason,
            UUID destinationUnitId) {
    }

    @Schema(description = "Metadados enviados junto com o arquivo")
    public record DocumentUploadDetails(@NotNull(message = "Informe o tipo de documento.") DocumentType type) {
    }

    @Schema(description = "Metadados do documento. O arquivo só sai em GET .../documents/{id}/content")
    public record DocumentDetails(DocumentType type, String fileName, String contentType, long sizeBytes, String sha256) {
    }

    public record ClinicalNoteDetails(
            @NotBlank(message = "Escreva a observação.") @Size(max = 20000)
            @Schema(description = "Texto completo. Na saída, só na consulta individual") String content,
            @Schema(description = "Início do texto, só nas listas", accessMode = Schema.AccessMode.READ_ONLY) String excerpt) {
    }
}
