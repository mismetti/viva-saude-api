package br.vivamais.saude.modules.patient.service;

import br.vivamais.saude.modules.auth.entity.Role;
import br.vivamais.saude.modules.auth.entity.User;
import br.vivamais.saude.modules.network.entity.HealthUnit;
import br.vivamais.saude.modules.network.repository.HealthUnitRepository;
import br.vivamais.saude.modules.patient.dto.PatientProfileDtos.AddressDto;
import br.vivamais.saude.modules.patient.dto.PatientProfileDtos.EmergencyContactDto;
import br.vivamais.saude.modules.patient.dto.PatientProfileDtos.PatientProfileResponse;
import br.vivamais.saude.modules.patient.dto.PatientProfileDtos.ReferenceUnit;
import br.vivamais.saude.modules.patient.dto.PatientProfileDtos.UpdatePatientProfileRequest;
import br.vivamais.saude.modules.patient.entity.PatientProfile;
import br.vivamais.saude.modules.patient.repository.PatientProfileRepository;
import br.vivamais.saude.modules.privacy.entity.AuditAction;
import br.vivamais.saude.modules.privacy.entity.AuditOutcome;
import br.vivamais.saude.modules.privacy.service.AuditService;
import br.vivamais.saude.modules.privacy.service.AuditService.AuditEntry;
import br.vivamais.saude.shared.exception.Exceptions.BusinessRuleException;
import br.vivamais.saude.shared.security.CurrentUser;
import br.vivamais.saude.shared.validation.Cns;
import br.vivamais.saude.shared.validation.Cpfs;
import br.vivamais.saude.shared.validation.Phone;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.Locale;
import java.util.UUID;

/** Cadastro do paciente: só o próprio paciente altera; profissional autorizado lê. */
@Service
public class PatientProfileService {

    private final PatientAccessPolicy policy;
    private final PatientDirectory directory;
    private final PatientProfileRepository profiles;
    private final HealthUnitRepository healthUnits;
    private final AuditService audit;
    private final Clock clock;

    public PatientProfileService(PatientAccessPolicy policy, PatientDirectory directory, PatientProfileRepository profiles,
                                 HealthUnitRepository healthUnits, AuditService audit, Clock clock) {
        this.policy = policy;
        this.directory = directory;
        this.profiles = profiles;
        this.healthUnits = healthUnits;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PatientProfileResponse get(CurrentUser user, UUID patientId) {
        User patient = requirePatient(user, patientId, AuditAction.READ_PATIENT_PROFILE);
        boolean self = user.id().equals(patientId);
        if (!self) {
            audit.record(entry(user, patientId, AuditAction.READ_PATIENT_PROFILE));
        }
        return toResponse(patient, profiles.findById(patientId).orElseGet(() -> new PatientProfile(patientId)), self);
    }

    @Transactional
    public PatientProfileResponse updateOwn(CurrentUser user, UpdatePatientProfileRequest r) {
        if (!user.is(Role.PACIENTE)) {
            throw new AccessDeniedException("só o paciente altera o próprio cadastro");
        }
        User patient = requirePatient(user, user.id(), AuditAction.PATIENT_PROFILE_UPDATED);
        if (r.referenceUnitId() != null && healthUnits.findById(r.referenceUnitId()).filter(HealthUnit::isActive).isEmpty()) {
            throw new BusinessRuleException("INVALID_HEALTH_UNIT", "Unidade de saúde não encontrada.");
        }
        String phone = Phone.Validator.normalize(r.phone());
        patient.setPersonalData(resolveCpf(patient, r.cpf()), phone, r.birthDate());
        patient.updatePersonalData(r.fullName().trim(), phone, r.birthDate());

        PatientProfile p = profiles.findById(user.id()).orElseGet(() -> new PatientProfile(user.id()));
        p.update(Cns.Validator.normalize(r.cns()), r.referenceUnitId(), clock.instant());
        AddressDto a = r.address();
        if (a == null) {
            p.updateAddress(null, null, null, null, null, null, null);
        } else {
            p.updateAddress(a.street().trim(), clean(a.number()), clean(a.complement()), clean(a.district()), a.city().trim(),
                    a.state().toUpperCase(Locale.ROOT), a.zipCode() == null ? null : a.zipCode().replace("-", ""));
        }
        EmergencyContactDto e = r.emergencyContact();
        if (e == null) {
            p.updateEmergencyContact(null, null, null);
        } else {
            p.updateEmergencyContact(e.name().trim(), clean(e.relationship()), Phone.Validator.normalize(e.phone()));
        }
        // CPF e CNS repetidos são barrados pelos índices únicos (409), sem dizer a quem pertencem.
        p = profiles.saveAndFlush(p);
        audit.recordAfterCommit(entry(user, user.id(), AuditAction.PATIENT_PROFILE_UPDATED));
        return toResponse(patient, p, true);
    }

    private User requirePatient(CurrentUser user, UUID patientId, AuditAction action) {
        policy.requireAccess(user, patientId, action);
        return directory.find(patientId).filter(u -> u.getRole() == Role.PACIENTE && u.isActive())
                .orElseThrow(PatientAccessPolicy.PatientAccessDeniedException::new);
    }

    private static String resolveCpf(User patient, String requested) {
        String cpf = clean(Cpfs.normalize(requested));
        if (cpf == null || cpf.equals(patient.getCpf())) {
            return patient.getCpf();
        }
        if (patient.getCpf() != null) {
            throw new BusinessRuleException("CPF_CHANGE_NOT_ALLOWED", "O CPF já cadastrado não pode ser alterado por aqui.");
        }
        return cpf;
    }

    private static AuditEntry entry(CurrentUser user, UUID patientId, AuditAction action) {
        return AuditEntry.of(action, AuditOutcome.SUCCESS).actor(user.id(), user.role().name()).subject(patientId)
                .resource("PATIENT", patientId.toString());
    }

    private PatientProfileResponse toResponse(User u, PatientProfile p, boolean self) {
        AddressDto address = p.getStreet() == null ? null : new AddressDto(p.getStreet(), p.getNumber(), p.getComplement(),
                p.getDistrict(), p.getCity(), p.getState(), p.getZipCode());
        EmergencyContactDto contact = p.getEmergencyName() == null ? null : new EmergencyContactDto(p.getEmergencyName(),
                p.getEmergencyRelationship(), p.getEmergencyPhone());
        ReferenceUnit unit = p.getReferenceUnitId() == null ? null : healthUnits.findById(p.getReferenceUnitId())
                .map(h -> new ReferenceUnit(h.getId(), h.getName())).orElse(null);
        return new PatientProfileResponse(u.getId(), u.getFullName(), u.getBirthDate(), Cpfs.mask(u.getCpf()),
                self ? p.getCns() : Cns.Validator.mask(p.getCns()), u.getPhone(), u.getEmail(), address, contact, unit, p.getUpdatedAt());
    }

    private static String clean(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
