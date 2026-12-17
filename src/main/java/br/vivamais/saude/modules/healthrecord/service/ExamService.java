package br.vivamais.saude.modules.healthrecord.service;

import br.vivamais.saude.modules.healthrecord.dto.CategoryDetails.ExamDetails;
import br.vivamais.saude.modules.healthrecord.dto.CategoryDetails.ExamParameterDto;
import br.vivamais.saude.modules.healthrecord.dto.HealthRecordDtos.HealthRecordResponse;
import br.vivamais.saude.modules.healthrecord.dto.HealthRecordDtos.HistoryPage;
import br.vivamais.saude.modules.healthrecord.dto.HealthRecordDtos.RecordFilter;
import br.vivamais.saude.modules.healthrecord.entity.ExamParameter;
import br.vivamais.saude.modules.healthrecord.entity.ExamRecord;
import br.vivamais.saude.modules.healthrecord.entity.ExamStatus;
import br.vivamais.saude.modules.healthrecord.entity.RecordCategory;
import br.vivamais.saude.modules.healthrecord.entity.RecordInit;
import br.vivamais.saude.modules.healthrecord.mapper.RecordHeaderMapper;
import br.vivamais.saude.modules.healthrecord.repository.ExamRecordRepository;
import br.vivamais.saude.modules.healthrecord.repository.RecordSpecs;
import br.vivamais.saude.shared.security.CurrentUser;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

import static br.vivamais.saude.modules.healthrecord.service.RecordSupport.clean;

/** Exames e resultados, sem interpretação automática. Laudo e parâmetros só na consulta individual. */
@Service
public class ExamService extends CategoryRecordService<ExamRecord, ExamDetails> {

    public ExamService(ExamRecordRepository repository, RecordSupport support, RecordHeaderMapper headers,
                       RevisionHistory history) {
        super(RecordCategory.EXAME, repository, support, headers, history);
    }

    public HistoryPage<HealthRecordResponse<ExamDetails>> list(CurrentUser user, UUID patientId, RecordFilter filter,
            ExamStatus status, int page, int size) {
        Specification<ExamRecord> extra = RecordSpecs.<ExamRecord>equal("status", status);
        return search(user, patientId, filter, extra, page, size);
    }

    @Override
    protected ExamRecord build(RecordInit init, ExamDetails d) {
        List<ExamParameter> parameters = d.parameters() == null ? List.of() : d.parameters().stream()
                .map(p -> new ExamParameter(p.name().trim(), p.value().trim(), clean(p.unit()), clean(p.referenceRange()))).toList();
        return new ExamRecord(init, d.status(), clean(d.laboratory()), clean(d.report()), parameters);
    }

    @Override
    protected ExamDetails toDetails(ExamRecord r, boolean full) {
        if (!full) {
            return new ExamDetails(r.getStatus(), r.getLaboratory(), null, null);
        }
        return new ExamDetails(r.getStatus(), r.getLaboratory(), r.getReport(), r.getParameters().stream()
                .map(p -> new ExamParameterDto(p.name(), p.value(), p.unit(), p.referenceRange())).toList());
    }
}
