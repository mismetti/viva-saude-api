package br.vivamais.saude.modules.patient.service;

import br.vivamais.saude.modules.auth.entity.Role;
import br.vivamais.saude.modules.auth.entity.User;
import br.vivamais.saude.modules.patient.dto.PatientDtos.AuthorizedPatientResponse;
import br.vivamais.saude.modules.patient.dto.PatientDtos.PatientSummaryResponse;
import br.vivamais.saude.modules.patient.entity.CareAccessGrant;
import br.vivamais.saude.modules.patient.repository.CareAccessGrantRepository;
import br.vivamais.saude.modules.privacy.entity.AuditAction;
import br.vivamais.saude.modules.privacy.entity.AuditOutcome;
import br.vivamais.saude.modules.privacy.service.AuditService;
import br.vivamais.saude.modules.privacy.service.AuditService.AuditEntry;
import br.vivamais.saude.shared.security.CurrentUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.Period;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Dados de identificação do paciente, sempre filtrados pela {@link PatientAccessPolicy}. */
@Service
public class PatientService {

    private final PatientAccessPolicy policy;
    private final PatientDirectory directory;
    private final CareAccessGrantRepository grants;
    private final AuditService audit;
    private final Clock clock;

    public PatientService(PatientAccessPolicy policy, PatientDirectory directory, CareAccessGrantRepository grants,
                          AuditService audit, Clock clock) {
        this.policy = policy;
        this.directory = directory;
        this.grants = grants;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PatientSummaryResponse summary(CurrentUser user, UUID patientId) {
        policy.requireAccess(user, patientId, AuditAction.READ_PATIENT_SUMMARY);
        User patient = directory.find(patientId).filter(u -> u.getRole() == Role.PACIENTE && u.isActive())
                .orElseThrow(PatientAccessPolicy.PatientAccessDeniedException::new);
        if (!user.id().equals(patientId)) {
            // Acesso de terceiro: aparece para o paciente em "Quem acessou meus dados".
            audit.record(AuditEntry.of(AuditAction.READ_PATIENT_SUMMARY, AuditOutcome.SUCCESS)
                    .actor(user.id(), user.role().name()).subject(patientId).resource("PATIENT", patientId.toString()));
        }
        return toSummary(patient);
    }

    /** Pacientes com autorização ativa para o profissional autenticado. */
    @Transactional(readOnly = true)
    public List<AuthorizedPatientResponse> authorizedPatients(CurrentUser professional) {
        List<CareAccessGrant> active = grants.findActiveByProfessional(professional.id(), clock.instant());
        Map<UUID, User> patients = active.stream().map(CareAccessGrant::getPatientId).distinct()
                .map(directory::find).flatMap(java.util.Optional::stream)
                .filter(User::isActive)
                .collect(Collectors.toMap(User::getId, Function.identity()));
        return active.stream().filter(g -> patients.containsKey(g.getPatientId()))
                .map(g -> new AuthorizedPatientResponse(g.getPatientId(), patients.get(g.getPatientId()).getFullName(),
                        g.getReason(), g.getGrantedAt(), g.getExpiresAt()))
                .toList();
    }

    private PatientSummaryResponse toSummary(User u) {
        LocalDate birth = u.getBirthDate();
        Integer age = birth == null ? null : Period.between(birth, LocalDate.now(clock.withZone(ZoneOffset.UTC))).getYears();
        return new PatientSummaryResponse(u.getId(), u.getFullName(), birth, age, u.getPhone());
    }
}
