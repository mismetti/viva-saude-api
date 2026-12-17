package br.vivamais.saude.modules.patient.service;

import br.vivamais.saude.modules.auth.entity.Permission;
import br.vivamais.saude.modules.patient.repository.CareAccessGrantRepository;
import br.vivamais.saude.modules.privacy.entity.AuditAction;
import br.vivamais.saude.modules.privacy.entity.AuditOutcome;
import br.vivamais.saude.modules.privacy.service.AuditService;
import br.vivamais.saude.modules.privacy.service.AuditService.AuditEntry;
import br.vivamais.saude.shared.exception.ApiException;
import br.vivamais.saude.shared.security.CurrentUser;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.util.UUID;

/**
 * Regra central de acesso a dados de um paciente. Todo serviço que lê ou grava dados de saúde
 * deve chamar {@link #requireAccess} com o usuário do token — nunca com um id vindo do cliente
 * como prova de identidade. O {@code patientId} da rota é só "qual paciente se quer ver"; quem decide
 * se pode é esta classe, com base no banco.
 * <ul>
 *   <li>PACIENTE: só quando {@code patientId} é o próprio id do token.</li>
 *   <li>PROFISSIONAL_SAUDE: só com autorização de atendimento ativa para aquele paciente.</li>
 *   <li>GESTOR e ADMIN: nunca (só dados agregados ou administrativos).</li>
 * </ul>
 * Negativas são auditadas e respondem 403 com a mesma mensagem, exista ou não o paciente.
 */
@Component
public class PatientAccessPolicy {

    private final CareAccessGrantRepository grants;
    private final PatientDirectory directory;
    private final AuditService audit;
    private final Clock clock;

    public PatientAccessPolicy(CareAccessGrantRepository grants, PatientDirectory directory, AuditService audit,
                               Clock clock) {
        this.grants = grants;
        this.directory = directory;
        this.audit = audit;
        this.clock = clock;
    }

    public boolean canAccess(CurrentUser user, UUID patientId) {
        if (user == null || patientId == null || user.role() == null) {
            return false;
        }
        if (user.has(Permission.PATIENT_DATA_SELF) && user.id().equals(patientId)) {
            return true;
        }
        return user.has(Permission.PATIENT_DATA_AUTHORIZED)
                && grants.hasActiveGrant(user.id(), patientId, clock.instant());
    }

    /** Lança 403 (e audita a tentativa) se o usuário não pode acessar os dados do paciente. */
    public void requireAccess(CurrentUser user, UUID patientId, AuditAction action) {
        if (!canAccess(user, patientId)) {
            AuditEntry entry = AuditEntry.of(action, AuditOutcome.DENIED)
                    .actor(user == null ? null : user.id(), user == null || user.role() == null ? null : user.role().name())
                    .resource("PATIENT", String.valueOf(patientId));
            // Só liga ao titular se ele existe (chave estrangeira); ids inventados ficam só em resource_id.
            if (patientId != null && directory.isPatient(patientId)) {
                entry.subject(patientId);
            }
            audit.record(entry);
            throw new PatientAccessDeniedException();
        }
    }

    public static class PatientAccessDeniedException extends ApiException {
        public PatientAccessDeniedException() {
            super(HttpStatus.FORBIDDEN, "PATIENT_ACCESS_DENIED", "Você não tem autorização para acessar os dados deste paciente.");
        }
    }
}
