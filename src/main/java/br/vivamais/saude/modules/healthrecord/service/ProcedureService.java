package br.vivamais.saude.modules.healthrecord.service;

import br.vivamais.saude.modules.healthrecord.dto.CategoryDetails.ProcedureDetails;
import br.vivamais.saude.modules.healthrecord.entity.MedicalProcedure;
import br.vivamais.saude.modules.healthrecord.entity.RecordCategory;
import br.vivamais.saude.modules.healthrecord.entity.RecordInit;
import br.vivamais.saude.modules.healthrecord.mapper.RecordHeaderMapper;
import br.vivamais.saude.modules.healthrecord.repository.MedicalProcedureRepository;
import org.springframework.stereotype.Service;

import static br.vivamais.saude.modules.healthrecord.service.RecordSupport.clean;

/** Procedimentos médicos. */
@Service
public class ProcedureService extends CategoryRecordService<MedicalProcedure, ProcedureDetails> {

    public ProcedureService(MedicalProcedureRepository repository, RecordSupport support, RecordHeaderMapper headers,
                            RevisionHistory history) {
        super(RecordCategory.PROCEDIMENTO, repository, support, headers, history);
    }

    @Override
    protected MedicalProcedure build(RecordInit init, ProcedureDetails d) {
        return new MedicalProcedure(init, clean(d.sigtapCode()), clean(d.professionalName()), clean(d.outcome()));
    }

    @Override
    protected ProcedureDetails toDetails(MedicalProcedure r, boolean full) {
        return new ProcedureDetails(r.getSigtapCode(), r.getProfessionalName(), r.getOutcome());
    }
}
