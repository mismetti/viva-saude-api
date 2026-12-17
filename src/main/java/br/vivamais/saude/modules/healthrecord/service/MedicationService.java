package br.vivamais.saude.modules.healthrecord.service;

import br.vivamais.saude.modules.healthrecord.dto.CategoryDetails.MedicationDetails;
import br.vivamais.saude.modules.healthrecord.dto.HealthRecordDtos.HealthRecordResponse;
import br.vivamais.saude.modules.healthrecord.dto.HealthRecordDtos.HistoryPage;
import br.vivamais.saude.modules.healthrecord.dto.HealthRecordDtos.RecordFilter;
import br.vivamais.saude.modules.healthrecord.entity.MedicationKind;
import br.vivamais.saude.modules.healthrecord.entity.MedicationRecord;
import br.vivamais.saude.modules.healthrecord.entity.MedicationUseStatus;
import br.vivamais.saude.modules.healthrecord.entity.RecordCategory;
import br.vivamais.saude.modules.healthrecord.entity.RecordInit;
import br.vivamais.saude.modules.healthrecord.entity.RecordSource;
import br.vivamais.saude.modules.healthrecord.mapper.RecordHeaderMapper;
import br.vivamais.saude.modules.healthrecord.repository.MedicationRecordRepository;
import br.vivamais.saude.modules.healthrecord.repository.RecordSpecs;
import br.vivamais.saude.shared.exception.Exceptions.BusinessRuleException;
import br.vivamais.saude.shared.security.CurrentUser;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;

import java.util.UUID;

import static br.vivamais.saude.modules.healthrecord.service.RecordSupport.clean;

/** Medicamentos prescritos, dispensados, administrados e declarados: fatos separados, nunca deduzidos um do outro. */
@Service
public class MedicationService extends CategoryRecordService<MedicationRecord, MedicationDetails> {

    private final MedicationRecordRepository medications;

    public MedicationService(MedicationRecordRepository repository, RecordSupport support, RecordHeaderMapper headers,
                             RevisionHistory history) {
        super(RecordCategory.MEDICAMENTO, repository, support, headers, history);
        this.medications = repository;
    }

    public HistoryPage<HealthRecordResponse<MedicationDetails>> list(CurrentUser user, UUID patientId, RecordFilter filter,
            MedicationKind kind, MedicationUseStatus useStatus, int page, int size) {
        Specification<MedicationRecord> extra = RecordSpecs.<MedicationRecord>equal("kind", kind)
                .and(RecordSpecs.equal("useStatus", useStatus));
        return search(user, patientId, filter, extra, page, size);
    }

    @Override
    protected MedicationRecord build(RecordInit init, MedicationDetails d) {
        MedicationKind kind = resolveKind(init.source(), d.kind());
        boolean hasUse = kind == MedicationKind.PRESCRITO || kind == MedicationKind.DECLARADO_PACIENTE;
        if (!hasUse && d.useStatus() != null) {
            throw invalid("A situação de uso só vale para medicamento prescrito ou declarado.");
        }
        if (clean(d.quantityDispensed()) != null && kind != MedicationKind.DISPENSADO) {
            throw invalid("A quantidade dispensada só vale para medicamento dispensado.");
        }
        if (d.startDate() != null && d.endDate() != null && d.endDate().isBefore(d.startDate())) {
            throw invalid("A data final deve ser igual ou posterior à inicial.");
        }
        boolean ended = d.endDate() != null && d.endDate().isBefore(support.today());
        if (ended && d.useStatus() == MedicationUseStatus.EM_USO) {
            throw invalid("Um medicamento com data final no passado não pode estar EM_USO.");
        }
        if (d.prescriptionId() != null) {
            requirePrescription(init.patientId(), kind, d.prescriptionId());
        }
        MedicationUseStatus use = d.useStatus();
        if (hasUse && use == null) {
            use = ended ? MedicationUseStatus.FINALIZADO : MedicationUseStatus.NAO_INFORMADO;
        }
        return new MedicationRecord(init, kind, clean(d.dosage()), clean(d.frequency()), clean(d.route()), d.startDate(),
                d.endDate(), use, clean(d.prescriberName()), clean(d.quantityDispensed()), d.prescriptionId());
    }

    @Override
    protected MedicationDetails toDetails(MedicationRecord r, boolean full) {
        return new MedicationDetails(r.getKind(), r.getDosage(), r.getFrequency(), r.getRoute(), r.getStartDate(), r.getEndDate(),
                r.getUseStatus(), r.getPrescriberName(), r.getQuantityDispensed(), r.getPrescriptionId());
    }

    /** Prescrever, dispensar, administrar e declarar são fatos distintos: corrigir não transforma um no outro. */
    @Override
    protected void checkCorrection(MedicationRecord current, MedicationRecord corrected) {
        if (current.getKind() != corrected.getKind()) {
            throw new BusinessRuleException("MEDICATION_KIND_NOT_ALLOWED",
                    "O tipo do medicamento não pode ser corrigido. Exclua o registro e crie outro.");
        }
    }

    /** Origem PACIENTE é sempre DECLARADO_PACIENTE, e vice-versa. O banco repete esta regra em um gatilho. */
    private static MedicationKind resolveKind(RecordSource source, MedicationKind requested) {
        if (source == RecordSource.PACIENTE) {
            if (requested != null && requested != MedicationKind.DECLARADO_PACIENTE) {
                throw new BusinessRuleException("MEDICATION_KIND_NOT_ALLOWED",
                        "Medicamento informado pelo paciente é sempre registrado como DECLARADO_PACIENTE.");
            }
            return MedicationKind.DECLARADO_PACIENTE;
        }
        if (requested == null) {
            throw invalid("Informe se o medicamento foi PRESCRITO, DISPENSADO ou ADMINISTRADO.");
        }
        if (requested == MedicationKind.DECLARADO_PACIENTE) {
            throw new BusinessRuleException("MEDICATION_KIND_NOT_ALLOWED",
                    "Para registrar um relato do paciente, use também a origem PACIENTE.");
        }
        return requested;
    }

    private void requirePrescription(UUID patientId, MedicationKind kind, UUID prescriptionId) {
        boolean linkable = kind == MedicationKind.DISPENSADO || kind == MedicationKind.ADMINISTRADO;
        if (!linkable || medications.findByIdAndPatientIdAndDeletedAtIsNull(prescriptionId, patientId)
                .filter(m -> m.getKind() == MedicationKind.PRESCRITO).isEmpty()) {
            throw new BusinessRuleException("INVALID_PRESCRIPTION",
                    "Só medicamento dispensado ou administrado aponta para uma prescrição, e ela deve ser do mesmo paciente.");
        }
    }

    private static BusinessRuleException invalid(String message) {
        return new BusinessRuleException("INVALID_MEDICATION", message);
    }
}
