package br.vivamais.saude.modules.healthrecord.service;

import br.vivamais.saude.modules.healthrecord.dto.HealthRecordDtos.DeletedRecordResponse;
import br.vivamais.saude.modules.healthrecord.dto.HealthRecordDtos.DeletionRequest;
import br.vivamais.saude.modules.healthrecord.dto.HealthRecordDtos.HistoryPage;
import br.vivamais.saude.modules.healthrecord.dto.HealthRecordDtos.RecordFilter;
import br.vivamais.saude.modules.healthrecord.dto.HealthRecordDtos.RecordHeader;
import br.vivamais.saude.modules.healthrecord.dto.HealthRecordDtos.RevisionResponse;
import br.vivamais.saude.modules.healthrecord.dto.HealthRecordDtos.TimelineItem;
import br.vivamais.saude.modules.healthrecord.entity.HealthRecordEntry;
import br.vivamais.saude.modules.healthrecord.entity.MedicationKind;
import br.vivamais.saude.modules.healthrecord.entity.RecordCategory;
import br.vivamais.saude.modules.healthrecord.entity.RecordRevision;
import br.vivamais.saude.modules.healthrecord.entity.RevisionType;
import br.vivamais.saude.modules.healthrecord.entity.VerificationStatus;
import br.vivamais.saude.modules.healthrecord.mapper.RecordHeaderMapper;
import br.vivamais.saude.modules.healthrecord.repository.HealthRecordEntryRepository;
import br.vivamais.saude.modules.healthrecord.repository.MedicationRecordRepository;
import br.vivamais.saude.modules.healthrecord.repository.MedicationRecordRepository.KindRow;
import br.vivamais.saude.modules.healthrecord.repository.RecordSpecs;
import br.vivamais.saude.modules.auth.entity.Permission;
import br.vivamais.saude.modules.privacy.entity.AuditAction;
import br.vivamais.saude.shared.exception.Exceptions.NotFoundException;
import br.vivamais.saude.shared.security.CurrentUser;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/** Histórico completo (linha do tempo de todas as categorias), verificação, exclusão lógica e versões anteriores. */
@Service
public class HealthHistoryService {

    private final HealthRecordEntryRepository entries;
    private final MedicationRecordRepository medications;
    private final RecordSupport support;
    private final RecordHeaderMapper headers;
    private final RevisionHistory history;

    public HealthHistoryService(HealthRecordEntryRepository entries, MedicationRecordRepository medications,
                                RecordSupport support, RecordHeaderMapper headers, RevisionHistory history) {
        this.entries = entries;
        this.medications = medications;
        this.support = support;
        this.headers = headers;
        this.history = history;
    }

    @Transactional(readOnly = true)
    public HistoryPage<TimelineItem> timeline(CurrentUser user, UUID patientId, List<RecordCategory> categories,
                                              RecordFilter filter, int page, int size) {
        support.requireAccess(user, patientId, AuditAction.READ_HEALTH_RECORD);
        Page<HealthRecordEntry> result = entries.findAll(
                RecordSpecs.<HealthRecordEntry>filter(patientId, filter).and(RecordSpecs.categories(categories)),
                support.pageable(filter, page, size));
        support.auditRead(user, patientId, AuditAction.READ_HEALTH_RECORD, "HISTORICO");
        Map<UUID, RecordHeader> byId = headers.toHeaders(result.getContent());
        List<UUID> medicationIds = result.getContent().stream()
                .filter(r -> r.getCategory() == RecordCategory.MEDICAMENTO).map(HealthRecordEntry::getId).toList();
        Map<UUID, MedicationKind> kinds = medicationIds.isEmpty() ? Map.of() : medications.findKinds(medicationIds).stream()
                .collect(Collectors.toMap(KindRow::getId, KindRow::getKind));
        List<TimelineItem> items = result.getContent().stream()
                .map(r -> new TimelineItem(byId.get(r.getId()), kinds.get(r.getId()))).toList();
        return RecordSupport.historyPage(result, items, RecordSupport.NOTICE);
    }

    /** Profissional autorizado confere um registro. A origem não muda: o declarado continua declarado, agora verificado. */
    @Transactional
    public RecordHeader changeVerification(CurrentUser user, UUID patientId, UUID id, VerificationStatus status) {
        if (!user.has(Permission.PATIENT_DATA_AUTHORIZED)) {
            throw new AccessDeniedException("só profissionais verificam registros");
        }
        support.requireAccess(user, patientId, AuditAction.HEALTH_RECORD_VERIFIED);
        HealthRecordEntry entry = load(patientId, id);
        if (entry.getVerificationStatus() != status) {
            Instant now = support.now();
            history.keep(entry, RevisionType.VERIFICACAO, user.id(), now, null, Map.of("record", headers.toHeader(entry)));
            entry.changeVerification(status, user.id(), now);
            entries.saveAndFlush(entry);
            support.auditWrite(user, patientId, AuditAction.HEALTH_RECORD_VERIFIED, id.toString());
        }
        return headers.toHeader(entry);
    }

    /** Exclusão lógica, só por quem registrou. O conteúdo continua no banco, com autor, data e motivo. */
    @Transactional
    public DeletedRecordResponse delete(CurrentUser user, UUID patientId, UUID id, DeletionRequest request) {
        support.requireAccess(user, patientId, AuditAction.HEALTH_RECORD_DELETED);
        HealthRecordEntry entry = load(patientId, id);
        support.requireChangeable(user, entry, request.version());
        Instant now = support.now();
        String reason = request.reason().trim();
        history.keep(entry, RevisionType.EXCLUSAO, user.id(), now, reason, Map.of("record", headers.toHeader(entry)));
        entry.delete(user.id(), now, reason);
        entries.saveAndFlush(entry);
        support.auditWrite(user, patientId, AuditAction.HEALTH_RECORD_DELETED, id.toString());
        return toDeleted(entry, headers.toHeader(entry));
    }

    /** Registros excluídos: só o próprio paciente vê. */
    @Transactional(readOnly = true)
    public HistoryPage<DeletedRecordResponse> deleted(CurrentUser user, int page, int size) {
        support.requireAccess(user, user.id(), AuditAction.READ_HEALTH_RECORD);
        Page<HealthRecordEntry> result = entries.findByPatientIdAndDeletedAtIsNotNullOrderByDeletedAtDesc(user.id(),
                PageRequest.of(page, size));
        Map<UUID, RecordHeader> byId = headers.toHeaders(result.getContent());
        List<DeletedRecordResponse> items = result.getContent().stream().map(r -> toDeleted(r, byId.get(r.getId()))).toList();
        return RecordSupport.historyPage(result, items, null);
    }

    /** Versões anteriores. Se o registro foi excluído, só o próprio paciente continua vendo. */
    @Transactional(readOnly = true)
    public HistoryPage<RevisionResponse> revisions(CurrentUser user, UUID patientId, UUID id, int page, int size) {
        support.requireAccess(user, patientId, AuditAction.READ_HEALTH_RECORD);
        entries.findByIdAndPatientId(id, patientId)
                .filter(r -> r.getDeletedAt() == null || user.id().equals(patientId))
                .orElseThrow(() -> new NotFoundException("Registro"));
        Page<RecordRevision> result = history.page(id, page, size);
        support.auditRead(user, patientId, AuditAction.READ_HEALTH_RECORD, id.toString());
        return RecordSupport.historyPage(result, history.toResponses(result.getContent()), null);
    }

    private HealthRecordEntry load(UUID patientId, UUID id) {
        return entries.findByIdAndPatientIdAndDeletedAtIsNull(id, patientId)
                .orElseThrow(() -> new NotFoundException("Registro"));
    }

    /** Só quem registrou exclui, então quem excluiu é sempre o responsável que já está no cabeçalho. */
    private static DeletedRecordResponse toDeleted(HealthRecordEntry r, RecordHeader header) {
        return new DeletedRecordResponse(header, r.getDeletedAt(), header.provenance().recordedBy(), r.getDeletionReason());
    }
}
