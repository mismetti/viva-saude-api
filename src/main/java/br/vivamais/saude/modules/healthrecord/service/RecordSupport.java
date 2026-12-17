package br.vivamais.saude.modules.healthrecord.service;

import br.vivamais.saude.modules.healthrecord.dto.HealthRecordDtos.CorrectedRecord;
import br.vivamais.saude.modules.healthrecord.dto.HealthRecordDtos.HistoryPage;
import br.vivamais.saude.modules.healthrecord.dto.HealthRecordDtos.NewRecord;
import br.vivamais.saude.modules.healthrecord.dto.HealthRecordDtos.RecordFilter;
import br.vivamais.saude.modules.healthrecord.entity.DatePrecision;
import br.vivamais.saude.modules.healthrecord.entity.RecordData;
import br.vivamais.saude.modules.healthrecord.entity.RecordInit;
import br.vivamais.saude.modules.healthrecord.entity.RecordSource;
import br.vivamais.saude.modules.healthrecord.entity.VerificationStatus;
import br.vivamais.saude.modules.healthrecord.repository.EncounterRepository;
import br.vivamais.saude.modules.auth.entity.Role;
import br.vivamais.saude.modules.network.entity.HealthUnit;
import br.vivamais.saude.modules.network.repository.HealthUnitRepository;
import br.vivamais.saude.modules.patient.service.PatientAccessPolicy;
import br.vivamais.saude.modules.patient.service.PatientDirectory;
import br.vivamais.saude.modules.privacy.entity.AuditAction;
import br.vivamais.saude.modules.privacy.entity.AuditOutcome;
import br.vivamais.saude.modules.privacy.service.AuditService;
import br.vivamais.saude.modules.privacy.service.AuditService.AuditEntry;
import br.vivamais.saude.shared.exception.ApiException;
import br.vivamais.saude.shared.exception.Exceptions.BusinessRuleException;
import br.vivamais.saude.shared.exception.Exceptions.ConflictException;
import br.vivamais.saude.shared.security.CurrentUser;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

/** Regras comuns a todas as categorias: acesso, procedência, auditoria e paginação. */
@Component
public class RecordSupport {

    public static final String NOTICE = "Este histórico reúne apenas os registros recebidos pelo VIVA+ Saúde. "
            + "A ausência de um registro não significa que o evento não ocorreu.";
    public static final String VACCINE_NOTICE = "A ausência de um registro de vacina não significa que ela não foi tomada: "
            + "a dose pode não ter sido registrada ou enviada ao VIVA+ Saúde. Confira a caderneta ou procure uma unidade de saúde.";

    private static final Sort NEWEST_FIRST = Sort.by(Sort.Order.desc("eventDate"), Sort.Order.desc("recordedAt"), Sort.Order.asc("id"));
    private static final String RESOURCE = "HEALTH_RECORD";

    private final PatientAccessPolicy policy;
    private final PatientDirectory directory;
    private final HealthUnitRepository healthUnits;
    private final EncounterRepository encounters;
    private final AuditService audit;
    private final Clock clock;

    public RecordSupport(PatientAccessPolicy policy, PatientDirectory directory, HealthUnitRepository healthUnits,
                         EncounterRepository encounters, AuditService audit, Clock clock) {
        this.policy = policy;
        this.directory = directory;
        this.healthUnits = healthUnits;
        this.encounters = encounters;
        this.audit = audit;
        this.clock = clock;
    }

    /** Toda operação começa aqui: 403 se o usuário do token não pode acessar este paciente. */
    public void requireAccess(CurrentUser user, UUID patientId, AuditAction action) {
        policy.requireAccess(user, patientId, action);
        directory.find(patientId).filter(u -> u.getRole() == Role.PACIENTE && u.isActive())
                .orElseThrow(PatientAccessPolicy.PatientAccessDeniedException::new);
    }

    /** Leitura por terceiro: aparece para o paciente em "Quem acessou meus dados". */
    public void auditRead(CurrentUser user, UUID patientId, AuditAction action, String resource) {
        if (!user.id().equals(patientId)) {
            audit.record(entry(user, patientId, action, resource));
        }
    }

    /** Escrita: sempre auditada, depois do commit. */
    public void auditWrite(CurrentUser user, UUID patientId, AuditAction action, String resource) {
        audit.recordAfterCommit(entry(user, patientId, action, resource));
    }

    private static AuditEntry entry(CurrentUser user, UUID patientId, AuditAction action, String resource) {
        return AuditEntry.of(action, AuditOutcome.SUCCESS).actor(user.id(), user.role().name()).subject(patientId)
                .resource(RESOURCE, resource);
    }

    /** Valida os dados comuns e define a procedência a partir do usuário do token, nunca só do que o cliente diz. */
    public RecordInit prepare(CurrentUser user, UUID patientId, NewRecord r) {
        RecordSource source = resolveSource(user, r.source());
        HealthUnit unit = checkLinks(patientId, source, r.eventDate(), r.healthUnitId(), r.encounterId());
        String informationSource = clean(r.informationSource());
        if (informationSource == null) {
            informationSource = switch (source) {
                case PACIENTE -> source.label();
                case UNIDADE_SAUDE -> unit.getName();
                default -> user.name();
            };
        }
        DatePrecision precision = precision(r.eventDatePrecision());
        return new RecordInit(patientId, r.title().trim(), clean(r.notes()), normalize(r.eventDate(), precision), precision,
                now(), user.id(), source, informationSource, initialVerification(source), r.healthUnitId(), r.encounterId());
    }

    /** Valores novos de uma correção; a procedência vem do registro atual. A verificação anterior deixa de valer. */
    public RecordInit prepareCorrection(RecordData current, CorrectedRecord r) {
        checkLinks(current.getPatientId(), current.getSource(), r.eventDate(), r.healthUnitId(), r.encounterId());
        if (current.getId().equals(r.encounterId())) {
            throw new BusinessRuleException("INVALID_ENCOUNTER", "Um atendimento não pode apontar para si mesmo.");
        }
        DatePrecision precision = precision(r.eventDatePrecision());
        return new RecordInit(current.getPatientId(), r.title().trim(), clean(r.notes()), normalize(r.eventDate(), precision),
                precision, current.getRecordedAt(), current.getRecordedBy(), current.getSource(), current.getInformationSource(),
                initialVerification(current.getSource()), r.healthUnitId(), r.encounterId());
    }

    /** Só quem registrou corrige ou exclui, e só a partir da versão mais recente. */
    public void requireChangeable(CurrentUser user, RecordData record, long version) {
        if (!user.id().equals(record.getRecordedBy())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "RECORD_NOT_OWNED", "Só quem fez o registro pode corrigir ou excluir.");
        }
        if (record.getVersion() != version) {
            throw new ConflictException("RECORD_CHANGED", "O registro mudou depois da sua consulta. Atualize e tente de novo.");
        }
    }

    private HealthUnit checkLinks(UUID patientId, RecordSource source, LocalDate eventDate, UUID healthUnitId, UUID encounterId) {
        if (eventDate.isAfter(today())) {
            throw new BusinessRuleException("EVENT_DATE_IN_FUTURE", "A data do evento não pode ser futura.");
        }
        HealthUnit unit = healthUnitId == null ? null : requireUnit(healthUnitId);
        if (source == RecordSource.UNIDADE_SAUDE && unit == null) {
            throw new BusinessRuleException("HEALTH_UNIT_REQUIRED", "Informe a unidade de saúde responsável pelo registro.");
        }
        if (encounterId != null && !encounters.existsByIdAndPatientIdAndDeletedAtIsNull(encounterId, patientId)) {
            throw new BusinessRuleException("INVALID_ENCOUNTER", "O atendimento informado não existe para este paciente.");
        }
        return unit;
    }

    private static DatePrecision precision(DatePrecision requested) {
        return requested == null ? DatePrecision.DIA : requested;
    }

    private static LocalDate normalize(LocalDate date, DatePrecision precision) {
        return switch (precision) {
            case DIA -> date;
            case MES -> date.withDayOfMonth(1);
            case ANO -> date.withDayOfYear(1);
        };
    }

    /** O que veio do paciente nasce sem verificação, mesmo quando um profissional anota o relato. */
    private static VerificationStatus initialVerification(RecordSource source) {
        return source == RecordSource.PACIENTE ? VerificationStatus.NAO_VERIFICADO : VerificationStatus.VERIFICADO;
    }

    private static RecordSource resolveSource(CurrentUser user, RecordSource requested) {
        if (user.is(Role.PACIENTE)) {
            if (requested != null && requested != RecordSource.PACIENTE) {
                throw new BusinessRuleException("SOURCE_NOT_ALLOWED", "Registros feitos pelo paciente têm sempre a origem PACIENTE.");
            }
            return RecordSource.PACIENTE;
        }
        if (requested == RecordSource.SISTEMA_EXTERNO) {
            throw new BusinessRuleException("SOURCE_NOT_ALLOWED", "Registros de sistema externo só entram por importação.");
        }
        return requested == null ? RecordSource.PROFISSIONAL_SAUDE : requested;
    }

    public HealthUnit requireUnit(UUID id) {
        return healthUnits.findById(id).filter(HealthUnit::isActive)
                .orElseThrow(() -> new BusinessRuleException("INVALID_HEALTH_UNIT", "Unidade de saúde não encontrada."));
    }

    public Pageable pageable(RecordFilter filter, int page, int size) {
        if (filter.from() != null && filter.to() != null && filter.from().isAfter(filter.to())) {
            throw new BusinessRuleException("INVALID_PERIOD", "A data inicial deve ser anterior ou igual à final.");
        }
        return PageRequest.of(page, size, NEWEST_FIRST);
    }

    public static <T> HistoryPage<T> historyPage(Page<?> page, List<T> items, String notice) {
        return new HistoryPage<>(items, page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages(), notice);
    }

    public Instant now() {
        return clock.instant();
    }

    public LocalDate today() {
        return LocalDate.now(clock.withZone(ZoneOffset.UTC));
    }

    /** Vazio vira {@code null}. */
    public static String clean(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
