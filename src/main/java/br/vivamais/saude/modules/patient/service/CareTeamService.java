package br.vivamais.saude.modules.patient.service;

import br.vivamais.saude.modules.auth.entity.Role;
import br.vivamais.saude.modules.auth.entity.User;
import br.vivamais.saude.modules.patient.dto.PatientDtos.AssignedProfessional;
import br.vivamais.saude.modules.patient.dto.PatientDtos.CareAccessGrantResponse;
import br.vivamais.saude.modules.patient.dto.PatientDtos.CareTeamPatientResponse;
import br.vivamais.saude.modules.patient.dto.PatientDtos.ProfessionalOptionResponse;
import br.vivamais.saude.modules.patient.dto.PatientDtos.TransferCareRequest;
import br.vivamais.saude.modules.patient.dto.PatientDtos.TransferCareResponse;
import br.vivamais.saude.modules.patient.entity.CareAccessGrant;
import br.vivamais.saude.modules.patient.repository.CareAccessGrantRepository;
import br.vivamais.saude.modules.privacy.entity.AuditAction;
import br.vivamais.saude.modules.privacy.entity.AuditOutcome;
import br.vivamais.saude.modules.privacy.service.AuditService;
import br.vivamais.saude.modules.privacy.service.AuditService.AuditEntry;
import br.vivamais.saude.shared.api.PageResponse;
import br.vivamais.saude.shared.exception.Exceptions.BusinessRuleException;
import br.vivamais.saude.shared.exception.Exceptions.ConflictException;
import br.vivamais.saude.shared.persistence.LikePatterns;
import br.vivamais.saude.shared.security.CurrentUser;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Period;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Visão da gestão sobre quem atende quem: lista os pacientes ativos com os profissionais autorizados e
 * transfere o atendimento de um profissional para outro. Mostra só identificação mínima (nome e idade),
 * nunca CPF nem dado de saúde. Cada transferência fica na auditoria e aparece para o paciente.
 */
@Service
public class CareTeamService {

    private final CareAccessGrantRepository grants;
    private final PatientDirectory directory;
    private final AuditService audit;
    private final Clock clock;

    public CareTeamService(CareAccessGrantRepository grants, PatientDirectory directory, AuditService audit,
                           Clock clock) {
        this.grants = grants;
        this.directory = directory;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PageResponse<CareTeamPatientResponse> patients(String search, int page, int size) {
        String pattern = search == null || search.isBlank() ? null : LikePatterns.contains(search);
        Page<User> patients = directory.activePatients(pattern,
                PageRequest.of(page, size, Sort.by("fullName").ascending()));
        Instant now = clock.instant();

        List<UUID> ids = patients.getContent().stream().map(User::getId).toList();
        List<CareAccessGrant> active = ids.isEmpty() ? List.of() : grants.findActiveByPatients(ids, now);
        Map<UUID, String> names = directory.names(active.stream().map(CareAccessGrant::getProfessionalId)
                .collect(Collectors.toSet()));
        Map<UUID, List<AssignedProfessional>> byPatient = active.stream().collect(Collectors.groupingBy(
                CareAccessGrant::getPatientId,
                Collectors.mapping(g -> new AssignedProfessional(g.getId(), g.getProfessionalId(),
                        names.get(g.getProfessionalId()), g.getReason(), g.getGrantedAt(), g.getExpiresAt()),
                        Collectors.toList())));

        LocalDate today = LocalDate.now(clock.withZone(ZoneOffset.UTC));
        return PageResponse.of(patients, u -> new CareTeamPatientResponse(u.getId(), u.getFullName(),
                u.getBirthDate() == null ? null : Period.between(u.getBirthDate(), today).getYears(),
                byPatient.getOrDefault(u.getId(), List.of())));
    }

    @Transactional(readOnly = true)
    public List<ProfessionalOptionResponse> professionals() {
        Map<UUID, Long> load = new HashMap<>();
        for (Object[] row : grants.countActivePatientsByProfessional(clock.instant())) {
            load.put((UUID) row[0], (Long) row[1]);
        }
        return directory.activeProfessionals().stream()
                .map(u -> new ProfessionalOptionResponse(u.getId(), u.getFullName(), load.getOrDefault(u.getId(), 0L)))
                .toList();
    }

    /**
     * Encerra a autorização do profissional de origem (se informado) e abre uma para o de destino, na mesma
     * transação. Tudo é validado antes de mudar qualquer coisa; a auditoria só é gravada depois do commit.
     */
    @Transactional
    public TransferCareResponse transfer(CurrentUser actor, TransferCareRequest request) {
        if (Objects.equals(request.fromProfessionalId(), request.toProfessionalId())) {
            throw new BusinessRuleException("SAME_PROFESSIONAL", "Escolha um profissional diferente do atual.");
        }
        User patient = activeWithRole(request.patientId(), Role.PACIENTE, "PATIENT_REQUIRED",
                "O paciente informado não está ativo.");
        User to = activeWithRole(request.toProfessionalId(), Role.PROFISSIONAL_SAUDE, "PROFESSIONAL_REQUIRED",
                "O profissional de destino não é um profissional de saúde ativo.");
        Instant now = clock.instant();

        CareAccessGrant from = null;
        if (request.fromProfessionalId() != null) {
            from = grants.findOpen(patient.getId(), request.fromProfessionalId())
                    .filter(g -> g.isActive(now))
                    .orElseThrow(() -> new BusinessRuleException("NOT_ASSIGNED",
                            "Este profissional não atende mais o paciente. Atualize a lista e tente de novo."));
        }
        CareAccessGrant existing = grants.findOpen(patient.getId(), to.getId()).orElse(null);
        if (existing != null && existing.isActive(now)) {
            throw new ConflictException("CARE_ACCESS_EXISTS", "O profissional escolhido já atende este paciente.");
        }

        if (existing != null) {
            existing.revoke(actor.id(), now); // vencida: fecha antes de abrir outra
        }
        if (from != null) {
            from.revoke(actor.id(), now);
        }
        grants.flush();
        CareAccessGrant created = grants.save(new CareAccessGrant(patient.getId(), to.getId(),
                request.reason().trim(), actor.id(), now, null));

        if (from != null) {
            audit.recordAfterCommit(AuditEntry.of(AuditAction.CARE_ACCESS_REVOKED, AuditOutcome.SUCCESS)
                    .actor(actor.id(), actor.role().name()).subject(patient.getId())
                    .resource("CARE_ACCESS_GRANT", from.getId().toString()));
        }
        audit.recordAfterCommit(AuditEntry.of(AuditAction.CARE_ACCESS_GRANTED, AuditOutcome.SUCCESS)
                .actor(actor.id(), actor.role().name()).subject(patient.getId())
                .resource("CARE_ACCESS_GRANT", created.getId().toString()));

        Map<UUID, String> names = directory.names(from == null ? List.of(to.getId())
                : List.of(to.getId(), from.getProfessionalId()));
        return new TransferCareResponse(
                from == null ? null : response(from, patient, names.get(from.getProfessionalId()), now),
                response(created, patient, to.getFullName(), now));
    }

    private User activeWithRole(UUID id, Role role, String code, String message) {
        return directory.find(id).filter(u -> u.getRole() == role && u.isActive())
                .orElseThrow(() -> new BusinessRuleException(code, message));
    }

    private static CareAccessGrantResponse response(CareAccessGrant g, User patient, String professionalName,
                                                    Instant now) {
        return new CareAccessGrantResponse(g.getId(), g.getPatientId(), patient.getFullName(), g.getProfessionalId(),
                professionalName, g.getReason(), g.getGrantedAt(), g.getExpiresAt(), g.isActive(now));
    }
}
