package br.vivamais.saude.modules.patient;

import br.vivamais.saude.modules.auth.entity.Role;
import br.vivamais.saude.modules.patient.repository.CareAccessGrantRepository;
import br.vivamais.saude.modules.patient.service.PatientAccessPolicy;
import br.vivamais.saude.modules.patient.service.PatientAccessPolicy.PatientAccessDeniedException;
import br.vivamais.saude.modules.patient.service.PatientDirectory;
import br.vivamais.saude.modules.privacy.entity.AuditAction;
import br.vivamais.saude.modules.privacy.entity.AuditOutcome;
import br.vivamais.saude.modules.privacy.service.AuditService;
import br.vivamais.saude.modules.privacy.service.AuditService.AuditEntry;
import br.vivamais.saude.shared.security.CurrentUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.Clock;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PatientAccessPolicyTest {

    @Mock CareAccessGrantRepository grants;
    @Mock PatientDirectory directory;
    @Mock AuditService audit;

    PatientAccessPolicy policy;
    final UUID marina = UUID.randomUUID();
    final UUID joao = UUID.randomUUID();
    final UUID ana = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        policy = new PatientAccessPolicy(grants, directory, audit, Clock.systemUTC());
        when(grants.hasActiveGrant(eq(ana), eq(marina), any())).thenReturn(true);
        when(directory.isPatient(marina)).thenReturn(true);
        when(directory.isPatient(joao)).thenReturn(true);
    }

    CurrentUser user(UUID id, Role role) {
        return new CurrentUser(id, role, "x", UUID.randomUUID());
    }

    @Test
    void patientSeesOnlyOwnData() {
        assertThat(policy.canAccess(user(marina, Role.PACIENTE), marina)).isTrue();
        assertThat(policy.canAccess(user(marina, Role.PACIENTE), joao)).isFalse();
    }

    @Test
    void professionalNeedsActiveGrant() {
        assertThat(policy.canAccess(user(ana, Role.PROFISSIONAL_SAUDE), marina)).isTrue();
        assertThat(policy.canAccess(user(ana, Role.PROFISSIONAL_SAUDE), joao)).isFalse();
    }

    @Test
    void managerAndAdminNeverSeePatientData() {
        UUID gestor = UUID.randomUUID();
        when(grants.hasActiveGrant(any(), any(), any())).thenReturn(true); // nem com autorização "forjada"
        assertThat(policy.canAccess(user(gestor, Role.GESTOR), marina)).isFalse();
        assertThat(policy.canAccess(user(gestor, Role.ADMIN), marina)).isFalse();
        // Mesmo usando o próprio id como "paciente": só PACIENTE tem PATIENT_DATA_SELF.
        assertThat(policy.canAccess(user(gestor, Role.GESTOR), gestor)).isFalse();
    }

    @Test
    void professionalCannotUseOwnIdAsPatient() {
        assertThat(policy.canAccess(user(ana, Role.PROFISSIONAL_SAUDE), ana)).isFalse();
    }

    @Test
    void denialIsAuditedAndLinkedToRealPatientOnly() {
        assertThatThrownBy(() -> policy.requireAccess(user(marina, Role.PACIENTE), joao, AuditAction.READ_PATIENT_SUMMARY))
                .isInstanceOf(PatientAccessDeniedException.class);
        ArgumentCaptor<AuditEntry> entry = ArgumentCaptor.forClass(AuditEntry.class);
        verify(audit).record(entry.capture());
        assertThat(entry.getValue().outcome()).isEqualTo(AuditOutcome.DENIED);
        assertThat(entry.getValue().subjectId()).isEqualTo(joao);

        UUID inventado = UUID.randomUUID();
        assertThatThrownBy(() -> policy.requireAccess(user(marina, Role.PACIENTE), inventado, AuditAction.READ_PATIENT_SUMMARY))
                .isInstanceOf(PatientAccessDeniedException.class);
        verify(audit, org.mockito.Mockito.times(2)).record(entry.capture());
        assertThat(entry.getValue().subjectId()).isNull();
    }

    @Test
    void allowedAccessIsNotAuditedAsDenied() {
        policy.requireAccess(user(marina, Role.PACIENTE), marina, AuditAction.READ_PATIENT_SUMMARY);
        verify(audit, never()).record(any());
    }
}
