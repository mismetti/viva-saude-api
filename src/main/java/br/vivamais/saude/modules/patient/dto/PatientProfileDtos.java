package br.vivamais.saude.modules.patient.dto;

import br.vivamais.saude.shared.validation.Cns;
import br.vivamais.saude.shared.validation.Cpf;
import br.vivamais.saude.shared.validation.Phone;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public final class PatientProfileDtos {

    private PatientProfileDtos() {
    }

    public record AddressDto(
            @NotBlank(message = "Informe o logradouro.") @Size(max = 160) String street,
            @Size(max = 20) String number,
            @Size(max = 80) String complement,
            @Size(max = 120) String district,
            @NotBlank(message = "Informe o município.") @Size(max = 120) String city,
            @NotBlank(message = "Informe a UF.") @Pattern(regexp = "[A-Za-z]{2}", message = "Use a sigla da UF.") @Schema(example = "PE") String state,
            @Pattern(regexp = "[0-9]{5}-?[0-9]{3}", message = "CEP inválido.") @Schema(example = "50000-000") String zipCode) {
    }

    public record EmergencyContactDto(
            @NotBlank(message = "Informe o nome do contato.") @Size(max = 160) String name,
            @Size(max = 60) @Schema(example = "Irmão") String relationship,
            @NotBlank(message = "Informe o telefone do contato.") @Phone String phone) {
    }

    public record ReferenceUnit(UUID id, String name) {
    }

    @Schema(description = "Cadastro do paciente. Campos sem valor não aparecem.")
    public record PatientProfileResponse(
            UUID id,
            String fullName,
            LocalDate birthDate,
            @Schema(description = "CPF sempre mascarado", example = "***.982.247-**") String cpf,
            @Schema(description = "Completo para o próprio paciente; mascarado para profissionais") String cns,
            String phone,
            String email,
            AddressDto address,
            EmergencyContactDto emergencyContact,
            ReferenceUnit referenceUnit,
            Instant updatedAt) {
    }

    @Schema(description = """
            Dados cadastrais de contato, como a gestão os vê: sem CPF, CNS, e-mail ou qualquer dado de saúde.""")
    public record PatientRegistrationResponse(
            UUID id,
            String fullName,
            String phone,
            AddressDto address,
            EmergencyContactDto emergencyContact,
            ReferenceUnit referenceUnit,
            @Schema(description = "Devolva em expectedUpdatedAt ao salvar") Instant updatedAt) {
    }

    @Schema(description = "Substitui os dados de contato: campo omitido fica vazio. Nome, CPF, CNS, nascimento e e-mail não mudam por aqui.")
    public record UpdatePatientRegistrationRequest(
            @Phone String phone,
            @Valid AddressDto address,
            @Valid EmergencyContactDto emergencyContact,
            UUID referenceUnitId,
            @Schema(description = "updatedAt lido antes de editar; se o cadastro mudou depois disso, a API responde 409") Instant expectedUpdatedAt,
            @NotBlank(message = "Informe o motivo da alteração.") @Size(min = 5, max = 300, message = "O motivo deve ter de 5 a 300 caracteres.")
            @Schema(example = "Paciente mudou de bairro e passou a ser atendido na USF Santo Amaro") String reason) {
    }

    @Schema(description = "Substitui o cadastro: campo opcional omitido fica vazio (menos o CPF). O e-mail é o da conta e não muda por aqui.")
    public record UpdatePatientProfileRequest(
            @NotBlank(message = "Informe o nome completo.") @Size(min = 3, max = 160, message = "O nome deve ter de 3 a 160 caracteres.") String fullName,
            @NotNull(message = "Informe a data de nascimento.") @Past(message = "A data de nascimento deve estar no passado.") LocalDate birthDate,
            @Cpf @Schema(description = "Só para contas que ainda não têm CPF. Depois de gravado, não muda por aqui.") String cpf,
            @Cns @Schema(example = "700000000000005") String cns,
            @Phone String phone,
            @Valid AddressDto address,
            @Valid EmergencyContactDto emergencyContact,
            UUID referenceUnitId) {
    }
}
