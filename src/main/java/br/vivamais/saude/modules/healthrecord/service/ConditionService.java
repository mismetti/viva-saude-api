package br.vivamais.saude.modules.healthrecord.service;

import br.vivamais.saude.modules.healthrecord.dto.CategoryDetails.ConditionDetails;
import br.vivamais.saude.modules.healthrecord.dto.HealthRecordDtos.HealthRecordResponse;
import br.vivamais.saude.modules.healthrecord.dto.HealthRecordDtos.HistoryPage;
import br.vivamais.saude.modules.healthrecord.dto.HealthRecordDtos.RecordFilter;
import br.vivamais.saude.modules.healthrecord.entity.ClinicalStatus;
import br.vivamais.saude.modules.healthrecord.entity.ConditionKind;
import br.vivamais.saude.modules.healthrecord.entity.HealthCondition;
import br.vivamais.saude.modules.healthrecord.entity.RecordCategory;
import br.vivamais.saude.modules.healthrecord.entity.RecordInit;
import br.vivamais.saude.modules.healthrecord.entity.RecordSource;
import br.vivamais.saude.modules.healthrecord.mapper.RecordHeaderMapper;
import br.vivamais.saude.modules.healthrecord.repository.HealthConditionRepository;
import br.vivamais.saude.modules.healthrecord.repository.RecordSpecs;
import br.vivamais.saude.shared.exception.Exceptions.BusinessRuleException;
import br.vivamais.saude.shared.security.CurrentUser;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;

import java.util.UUID;

import static br.vivamais.saude.modules.healthrecord.service.RecordSupport.clean;

/** Condições referidas e diagnósticos, sem confundir os dois. */
@Service
public class ConditionService extends CategoryRecordService<HealthCondition, ConditionDetails> {

    public ConditionService(HealthConditionRepository repository, RecordSupport support, RecordHeaderMapper headers,
                            RevisionHistory history) {
        super(RecordCategory.CONDICAO, repository, support, headers, history);
    }

    public HistoryPage<HealthRecordResponse<ConditionDetails>> list(CurrentUser user, UUID patientId, RecordFilter filter,
            ConditionKind kind, ClinicalStatus clinicalStatus, int page, int size) {
        Specification<HealthCondition> extra = RecordSpecs.<HealthCondition>equal("kind", kind)
                .and(RecordSpecs.equal("clinicalStatus", clinicalStatus));
        return search(user, patientId, filter, extra, page, size);
    }

    @Override
    protected HealthCondition build(RecordInit init, ConditionDetails d) {
        if (d.kind() == ConditionKind.DIAGNOSTICO && init.source() == RecordSource.PACIENTE) {
            throw new BusinessRuleException("DIAGNOSIS_NOT_ALLOWED",
                    "Diagnóstico só pode ser registrado por profissional ou unidade de saúde. Use o tipo CONDICAO.");
        }
        if (d.resolvedOn() != null && d.clinicalStatus() != ClinicalStatus.RESOLVIDA) {
            throw new BusinessRuleException("INVALID_CONDITION", "A data de resolução só vale para condição RESOLVIDA.");
        }
        return new HealthCondition(init, d.kind(), clean(d.cid10()), d.clinicalStatus(), d.resolvedOn());
    }

    @Override
    protected ConditionDetails toDetails(HealthCondition r, boolean full) {
        return new ConditionDetails(r.getKind(), r.getCid10(), r.getClinicalStatus(), r.getResolvedOn());
    }
}
