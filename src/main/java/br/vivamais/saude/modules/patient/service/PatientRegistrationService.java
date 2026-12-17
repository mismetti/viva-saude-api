package br.vivamais.saude.modules.patient.service;

import br.vivamais.saude.modules.auth.entity.Role;
import br.vivamais.saude.modules.auth.entity.User;
import br.vivamais.saude.modules.network.entity.HealthUnit;
import br.vivamais.saude.modules.network.repository.HealthUnitRepository;
import br.vivamais.saude.modules.patient.dto.PatientProfileDtos.AddressDto;
import br.vivamais.saude.modules.patient.dto.PatientProfileDtos.EmergencyContactDto;
import br.vivamais.saude.modules.patient.dto.PatientProfileDtos.PatientRegistrationResponse;
import br.vivamais.saude.modules.patient.dto.PatientProfileDtos.ReferenceUnit;
import br.vivamais.saude.modules.patient.dto.PatientProfileDtos.UpdatePatientRegistrationRequest;
import br.vivamais.saude.modules.patient.entity.PatientProfile;
import br.vivamais.saude.modules.patient.repository.PatientProfileRepository;
import br.vivamais.saude.modules.privacy.entity.AuditAction;
import br.vivamais.saude.modules.privacy.entity.AuditOutcome;
import br.vivamais.saude.modules.privacy.service.AuditService;
import br.vivamais.saude.modules.privacy.service.AuditService.AuditEntry;
import br.vivamais.saude.shared.exception.Exceptions.BusinessRuleException;
import br.vivamais.saude.shared.exception.Exceptions.ConflictException;
import br.vivamais.saude.shared.security.CurrentUser;
import br.vivamais.saude.shared.validation.Phone;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

/**
 * Dados de contato do paciente mantidos pela gestão: telefone, endereço, contato de emergência e unidade de
 * referência. Não lê nem altera identificação (nome, CPF, CNS, nascimento, e-mail) nem qualquer dado de saúde.
 * Toda leitura e alteração fica na auditoria e aparece para o paciente em "quem acessou meus dados".
 */
@Service
public class PatientRegistrationService {

    private final PatientDirectory directory;
    private final PatientProfileRepository profiles;
    private final HealthUnitRepository healthUnits;
    private final AuditService audit;
    private final Clock clock;

    public PatientRegistrationService(PatientDirectory directory, PatientProfileRepository profiles,
                                      HealthUnitRepository healthUnits, AuditService audit, Clock clock) {
        this.directory = directory;
        this.profiles = profiles;
        this.healthUnits = healthUnits;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PatientRegistrationResponse get(CurrentUser actor, UUID patientId) {
        User patient = activePatient(patientId);
        PatientProfile profile = profiles.findById(patientId).orElseGet(() -> new PatientProfile(patientId));
        audit.record(entry(actor, patientId, AuditAction.READ_PATIENT_REGISTRATION));
        return toResponse(patient, profile);
    }

    @Transactional
    public PatientRegistrationResponse update(CurrentUser actor, UUID patientId, UpdatePatientRegistrationRequest r) {
        User patient = activePatient(patientId);
        PatientProfile p = profiles.findById(patientId).orElseGet(() -> new PatientProfile(patientId));
        if (!sameInstant(p.getUpdatedAt(), r.expectedUpdatedAt())) {
            throw new ConflictException("REGISTRATION_CHANGED",
                    "O cadastro foi alterado depois que você abriu. Feche e abra de novo para ver a versão atual.");
        }
        if (r.referenceUnitId() != null && !r.referenceUnitId().equals(p.getReferenceUnitId())
                && healthUnits.findById(r.referenceUnitId()).filter(HealthUnit::isActive).isEmpty()) {
            throw new BusinessRuleException("INVALID_HEALTH_UNIT", "Unidade de saúde não encontrada.");
        }

        List<String> changed = new ArrayList<>();
        String phone = Phone.Validator.normalize(r.phone());
        if (!Objects.equals(phone, patient.getPhone())) {
            changed.add("phone");
            patient.updatePersonalData(patient.getFullName(), phone, patient.getBirthDate());
        }

        AddressDto a = r.address();
        String[] address = a == null ? new String[7] : new String[] {a.street().trim(), clean(a.number()),
                clean(a.complement()), clean(a.district()), a.city().trim(), a.state().toUpperCase(Locale.ROOT),
                a.zipCode() == null ? null : a.zipCode().replace("-", "")};
        String[] currentAddress = {p.getStreet(), p.getNumber(), p.getComplement(), p.getDistrict(), p.getCity(),
                p.getState(), p.getZipCode()};
        if (!Arrays.equals(address, currentAddress)) {
            changed.add("address");
            p.updateAddress(address[0], address[1], address[2], address[3], address[4], address[5], address[6]);
        }

        EmergencyContactDto e = r.emergencyContact();
        String[] contact = e == null ? new String[3]
                : new String[] {e.name().trim(), clean(e.relationship()), Phone.Validator.normalize(e.phone())};
        if (!Arrays.equals(contact, new String[] {p.getEmergencyName(), p.getEmergencyRelationship(), p.getEmergencyPhone()})) {
            changed.add("emergencyContact");
            p.updateEmergencyContact(contact[0], contact[1], contact[2]);
        }

        if (!Objects.equals(r.referenceUnitId(), p.getReferenceUnitId())) {
            changed.add("referenceUnit");
        }
        if (changed.isEmpty()) {
            return toResponse(patient, p);
        }
        p.update(p.getCns(), r.referenceUnitId(), clock.instant());
        p = profiles.saveAndFlush(p);
        // Só os nomes dos campos e o motivo: os valores não vão para a auditoria.
        audit.recordAfterCommit(entry(actor, patientId, AuditAction.PATIENT_REGISTRATION_UPDATED)
                .detail("fields", changed).detail("reason", r.reason().trim()));
        return toResponse(patient, p);
    }

    private User activePatient(UUID id) {
        return directory.find(id).filter(u -> u.getRole() == Role.PACIENTE && u.isActive())
                .orElseThrow(() -> new BusinessRuleException("PATIENT_REQUIRED", "O paciente informado não está ativo."));
    }

    /** O banco guarda microssegundos; o cliente devolve o que leu. */
    private static boolean sameInstant(Instant stored, Instant expected) {
        if (stored == null || expected == null) {
            return stored == null;
        }
        return stored.truncatedTo(ChronoUnit.MICROS).equals(expected.truncatedTo(ChronoUnit.MICROS));
    }

    private PatientRegistrationResponse toResponse(User u, PatientProfile p) {
        AddressDto address = p.getStreet() == null ? null : new AddressDto(p.getStreet(), p.getNumber(), p.getComplement(),
                p.getDistrict(), p.getCity(), p.getState(), p.getZipCode());
        EmergencyContactDto contact = p.getEmergencyName() == null ? null : new EmergencyContactDto(p.getEmergencyName(),
                p.getEmergencyRelationship(), p.getEmergencyPhone());
        ReferenceUnit unit = p.getReferenceUnitId() == null ? null : healthUnits.findById(p.getReferenceUnitId())
                .map(h -> new ReferenceUnit(h.getId(), h.getName())).orElse(null);
        return new PatientRegistrationResponse(u.getId(), u.getFullName(), u.getPhone(), address, contact, unit,
                p.getUpdatedAt());
    }

    private static AuditEntry entry(CurrentUser actor, UUID patientId, AuditAction action) {
        return AuditEntry.of(action, AuditOutcome.SUCCESS).actor(actor.id(), actor.role().name()).subject(patientId)
                .resource("PATIENT", patientId.toString());
    }

    private static String clean(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
