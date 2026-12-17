package br.vivamais.saude.modules.patient.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class PatientDtos {

    private PatientDtos() {
    }

    @Schema(description = "Resumo de identificação do paciente (sem CPF e sem dados de saúde)")
    public record PatientSummaryResponse(UUID id, String fullName, LocalDate birthDate, Integer age, String phone) {
    }

    @Schema(description = "Paciente que autorizou o atendimento pelo profissional autenticado")
    public record AuthorizedPatientResponse(UUID patientId, String fullName, String reason, Instant grantedAt,
                                            Instant expiresAt) {
    }

    @Schema(description = "Concessão de acesso de um profissional aos dados de um paciente")
    public record GrantCareAccessRequest(
            @NotNull(message = "Informe o paciente.") UUID patientId,
            @NotNull(message = "Informe o profissional.") UUID professionalId,
            @NotBlank(message = "Informe o motivo.") @Size(max = 200)
            @Schema(example = "Acompanhamento na UBS Vila Nova") String reason,
            @Future(message = "A validade deve estar no futuro.")
            @Schema(description = "Opcional. Sem data, vale até ser revogada.") Instant expiresAt) {
    }

    @Schema(description = "Paciente ativo e os profissionais que o atendem (visão da gestão; sem CPF e sem dados de saúde)")
    public record CareTeamPatientResponse(UUID patientId, String fullName, Integer age,
                                          List<AssignedProfessional> professionals) {
    }

    @Schema(description = "Profissional com autorização ativa para atender o paciente")
    public record AssignedProfessional(UUID grantId, UUID professionalId, String fullName, String reason,
                                       Instant grantedAt, Instant expiresAt) {
    }

    @Schema(description = "Profissional de saúde ativo e quantos pacientes atende hoje")
    public record ProfessionalOptionResponse(UUID id, String fullName, long activePatients) {
    }

    @Schema(description = "Transferência do atendimento de um paciente para outro profissional")
    public record TransferCareRequest(
            @NotNull(message = "Informe o paciente.") UUID patientId,
            @Schema(description = "Profissional que deixa de atender. Vazio: só atribui o novo profissional.")
            UUID fromProfessionalId,
            @NotNull(message = "Informe o profissional que vai assumir o atendimento.") UUID toProfessionalId,
            @NotBlank(message = "Informe o motivo da transferência.") @Size(max = 200)
            @Schema(example = "Remanejamento de equipe da UBS Vila Nova") String reason) {
    }

    @Schema(description = "Resultado da transferência: autorização encerrada (se houver) e a nova")
    public record TransferCareResponse(CareAccessGrantResponse revoked, CareAccessGrantResponse granted) {
    }

    public record CareAccessGrantResponse(UUID id, UUID patientId, String patientName, UUID professionalId,
                                          String professionalName, String reason, Instant grantedAt,
                                          Instant expiresAt, boolean active) {
    }
}
