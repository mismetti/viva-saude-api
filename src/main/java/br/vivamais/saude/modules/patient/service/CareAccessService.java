package br.vivamais.saude.modules.patient.service;

import br.vivamais.saude.modules.auth.entity.Role;
import br.vivamais.saude.modules.auth.entity.User;
import br.vivamais.saude.modules.patient.dto.PatientDtos.CareAccessGrantResponse;
import br.vivamais.saude.modules.patient.dto.PatientDtos.GrantCareAccessRequest;
import br.vivamais.saude.modules.patient.entity.CareAccessGrant;
import br.vivamais.saude.modules.patient.repository.CareAccessGrantRepository;
import br.vivamais.saude.modules.privacy.entity.AuditAction;
import br.vivamais.saude.modules.privacy.entity.AuditOutcome;
import br.vivamais.saude.modules.privacy.service.AuditService;
import br.vivamais.saude.modules.privacy.service.AuditService.AuditEntry;
import br.vivamais.saude.shared.exception.Exceptions.BusinessRuleException;
import br.vivamais.saude.shared.exception.Exceptions.ConflictException;
import br.vivamais.saude.shared.exception.Exceptions.NotFoundException;
import br.vivamais.saude.shared.security.CurrentUser;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Autorizações de atendimento. GESTOR e ADMIN concedem e revogam (a transferência fica em {@link CareTeamService}); o paciente vê quem tem acesso aos dados dele e
 * pode revogar; o profissional vê as autorizações que recebeu.
 * (Quando o módulo de consultas existir, ele poderá conceder automaticamente ao agendar.)
 */
@Service
public class CareAccessService {

    private final CareAccessGrantRepository grants;
    private final PatientDirectory directory;
    private final AuditService audit;
    private final Clock clock;

    public CareAccessService(CareAccessGrantRepository grants, PatientDirectory directory, AuditService audit,
                             Clock clock) {
        this.grants = grants;
        this.directory = directory;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional
    public CareAccessGrantResponse grant(CurrentUser admin, GrantCareAccessRequest request) {
        User patient = activeWithRole(request.patientId(), Role.PACIENTE, "PATIENT_REQUIRED",
                "O usuário informado como paciente não é um paciente ativo.");
        User professional = activeWithRole(request.professionalId(), Role.PROFISSIONAL_SAUDE, "PROFESSIONAL_REQUIRED",
                "O usuário informado como profissional não é um profissional de saúde ativo.");
        Instant now = clock.instant();
        grants.findOpen(patient.getId(), professional.getId()).ifPresent(g -> {
            if (g.isActive(now)) {
                throw new ConflictException("CARE_ACCESS_EXISTS", "Já existe uma autorização ativa para este par.");
            }
            g.revoke(admin.id(), now); // vencida: fecha antes de abrir outra
        });
        grants.flush();
        CareAccessGrant g = grants.save(new CareAccessGrant(patient.getId(), professional.getId(),
                request.reason().trim(), admin.id(), now, request.expiresAt()));
        audit.record(AuditEntry.of(AuditAction.CARE_ACCESS_GRANTED, AuditOutcome.SUCCESS)
                .actor(admin.id(), admin.role().name()).subject(patient.getId())
                .resource("CARE_ACCESS_GRANT", g.getId().toString()));
        return toResponse(g, patient, professional, now);
    }

    /** A gestão revoga qualquer autorização; o paciente, só as que são sobre ele. */
    @Transactional
    public CareAccessGrantResponse revoke(CurrentUser user, UUID grantId) {
        CareAccessGrant g = grants.findById(grantId).orElseThrow(() -> new NotFoundException("Autorização"));
        boolean isManager = user.has(br.vivamais.saude.modules.auth.entity.Permission.CARE_ACCESS_MANAGE);
        boolean isOwner = user.is(Role.PACIENTE) && user.id().equals(g.getPatientId());
        if (!isManager && !isOwner) {
            // Mesma resposta de "não existe" para não revelar autorizações de outros pacientes.
            throw new NotFoundException("Autorização");
        }
        Instant now = clock.instant();
        g.revoke(user.id(), now);
        audit.record(AuditEntry.of(AuditAction.CARE_ACCESS_REVOKED, AuditOutcome.SUCCESS)
                .actor(user.id(), user.role().name()).subject(g.getPatientId())
                .resource("CARE_ACCESS_GRANT", g.getId().toString()));
        return toResponse(g, now);
    }

    /** Paciente: quem pode ver meus dados. Profissional: quem me autorizou. */
    @Transactional(readOnly = true)
    public List<CareAccessGrantResponse> mine(CurrentUser user) {
        Instant now = clock.instant();
        List<CareAccessGrant> list = switch (user.role()) {
            case PACIENTE -> grants.findByPatientIdOrderByGrantedAtDesc(user.id());
            case PROFISSIONAL_SAUDE -> grants.findActiveByProfessional(user.id(), now);
            default -> throw new AccessDeniedException("perfil sem autorizações de atendimento");
        };
        return list.stream().map(g -> toResponse(g, now)).toList();
    }

    private User activeWithRole(UUID id, Role role, String code, String message) {
        return directory.find(id).filter(u -> u.getRole() == role && u.isActive())
                .orElseThrow(() -> new BusinessRuleException(code, message));
    }

    private CareAccessGrantResponse toResponse(CareAccessGrant g, Instant now) {
        return toResponse(g, directory.find(g.getPatientId()).orElse(null),
                directory.find(g.getProfessionalId()).orElse(null), now);
    }

    private static CareAccessGrantResponse toResponse(CareAccessGrant g, User patient, User professional, Instant now) {
        return new CareAccessGrantResponse(g.getId(), g.getPatientId(), patient == null ? null : patient.getFullName(),
                g.getProfessionalId(), professional == null ? null : professional.getFullName(), g.getReason(),
                g.getGrantedAt(), g.getExpiresAt(), g.isActive(now));
    }
}
