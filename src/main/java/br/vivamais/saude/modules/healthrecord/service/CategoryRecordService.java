package br.vivamais.saude.modules.healthrecord.service;

import br.vivamais.saude.modules.healthrecord.dto.HealthRecordDtos.CorrectedRecord;
import br.vivamais.saude.modules.healthrecord.dto.HealthRecordDtos.CorrectionRequest;
import br.vivamais.saude.modules.healthrecord.dto.HealthRecordDtos.HealthRecordRequest;
import br.vivamais.saude.modules.healthrecord.dto.HealthRecordDtos.HealthRecordResponse;
import br.vivamais.saude.modules.healthrecord.dto.HealthRecordDtos.HistoryPage;
import br.vivamais.saude.modules.healthrecord.dto.HealthRecordDtos.RecordFilter;
import br.vivamais.saude.modules.healthrecord.dto.HealthRecordDtos.RecordHeader;
import br.vivamais.saude.modules.healthrecord.entity.HealthRecord;
import br.vivamais.saude.modules.healthrecord.entity.RecordCategory;
import br.vivamais.saude.modules.healthrecord.entity.RecordInit;
import br.vivamais.saude.modules.healthrecord.entity.RevisionType;
import br.vivamais.saude.modules.healthrecord.mapper.RecordHeaderMapper;
import br.vivamais.saude.modules.healthrecord.repository.HealthRecordRepository;
import br.vivamais.saude.modules.healthrecord.repository.RecordSpecs;
import br.vivamais.saude.modules.privacy.entity.AuditAction;
import br.vivamais.saude.shared.exception.Exceptions.NotFoundException;
import br.vivamais.saude.shared.security.CurrentUser;
import org.springframework.data.domain.Page;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Consulta e criação comuns às categorias. Cada subclasse só diz como montar a entidade, quais regras
 * próprias valem e o que sai nos detalhes.
 *
 * @param <E> entidade da categoria
 * @param <D> detalhes da categoria na API
 */
@Transactional(readOnly = true)
public abstract class CategoryRecordService<E extends HealthRecord, D> {

    protected final RecordSupport support;
    private final RecordCategory category;
    private final HealthRecordRepository<E> repository;
    private final RecordHeaderMapper headers;
    private final RevisionHistory history;

    protected CategoryRecordService(RecordCategory category, HealthRecordRepository<E> repository, RecordSupport support,
                                    RecordHeaderMapper headers, RevisionHistory history) {
        this.category = category;
        this.repository = repository;
        this.support = support;
        this.headers = headers;
        this.history = history;
    }

    /** Valida as regras da categoria e monta a entidade (422 quando algo não é permitido). */
    protected abstract E build(RecordInit init, D details);

    /** @param full {@code false} nas listas: textos longos ficam de fora */
    protected abstract D toDetails(E record, boolean full);

    /** Regras da categoria sobre o que uma correção não pode mudar. */
    protected void checkCorrection(E current, E corrected) {
    }

    protected String notice() {
        return RecordSupport.NOTICE;
    }

    public HistoryPage<HealthRecordResponse<D>> list(CurrentUser user, UUID patientId, RecordFilter filter, int page, int size) {
        return search(user, patientId, filter, Specification.unrestricted(), page, size);
    }

    protected HistoryPage<HealthRecordResponse<D>> search(CurrentUser user, UUID patientId, RecordFilter filter,
                                                          Specification<E> extra, int page, int size) {
        support.requireAccess(user, patientId, AuditAction.READ_HEALTH_RECORD);
        Page<E> result = repository.findAll(RecordSpecs.<E>filter(patientId, filter).and(extra),
                support.pageable(filter, page, size));
        support.auditRead(user, patientId, AuditAction.READ_HEALTH_RECORD, category.name());
        Map<UUID, RecordHeader> byId = headers.toHeaders(result.getContent());
        List<HealthRecordResponse<D>> items = result.getContent().stream()
                .map(r -> new HealthRecordResponse<>(byId.get(r.getId()), null, toDetails(r, false))).toList();
        return RecordSupport.historyPage(result, items, notice());
    }

    public HealthRecordResponse<D> find(CurrentUser user, UUID patientId, UUID id) {
        support.requireAccess(user, patientId, AuditAction.READ_HEALTH_RECORD);
        E record = load(patientId, id);
        support.auditRead(user, patientId, AuditAction.READ_HEALTH_RECORD, id.toString());
        return toResponse(record);
    }

    @Transactional
    public HealthRecordResponse<D> create(CurrentUser user, UUID patientId, HealthRecordRequest<D> request) {
        support.requireAccess(user, patientId, AuditAction.HEALTH_RECORD_CREATED);
        return save(user, build(support.prepare(user, patientId, request.record()), request.details()));
    }

    @Transactional
    public HealthRecordResponse<D> correct(CurrentUser user, UUID patientId, UUID id, CorrectionRequest<D> request) {
        support.requireAccess(user, patientId, AuditAction.HEALTH_RECORD_CORRECTED);
        return correct(user, load(patientId, id), request.version(), request.reason(), request.record(), request.details());
    }

    protected HealthRecordResponse<D> correct(CurrentUser user, E current, long version, String reason,
                                              CorrectedRecord record, D details) {
        support.requireChangeable(user, current, version);
        E corrected = build(support.prepareCorrection(current, record), details);
        checkCorrection(current, corrected);
        Instant now = support.now();
        history.keep(current, RevisionType.CORRECAO, user.id(), now, reason.trim(), toResponse(current));
        current.correct(corrected, user.id(), now);
        repository.saveAndFlush(current);
        support.auditWrite(user, current.getPatientId(), AuditAction.HEALTH_RECORD_CORRECTED, current.getId().toString());
        return toResponse(current);
    }

    protected HealthRecordResponse<D> save(CurrentUser user, E entity) {
        E saved = repository.saveAndFlush(entity);
        support.auditWrite(user, saved.getPatientId(), AuditAction.HEALTH_RECORD_CREATED, saved.getId().toString());
        return toResponse(saved);
    }

    protected E load(UUID patientId, UUID id) {
        return repository.findByIdAndPatientIdAndDeletedAtIsNull(id, patientId).orElseThrow(() -> new NotFoundException("Registro"));
    }

    private HealthRecordResponse<D> toResponse(E record) {
        return new HealthRecordResponse<>(headers.toHeader(record), record.getNotes(), toDetails(record, true));
    }
}
