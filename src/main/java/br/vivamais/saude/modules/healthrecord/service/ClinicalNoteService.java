package br.vivamais.saude.modules.healthrecord.service;

import br.vivamais.saude.modules.healthrecord.dto.CategoryDetails.ClinicalNoteDetails;
import br.vivamais.saude.modules.healthrecord.entity.ClinicalNote;
import br.vivamais.saude.modules.healthrecord.entity.RecordCategory;
import br.vivamais.saude.modules.healthrecord.entity.RecordInit;
import br.vivamais.saude.modules.healthrecord.entity.RecordSource;
import br.vivamais.saude.modules.healthrecord.mapper.RecordHeaderMapper;
import br.vivamais.saude.modules.healthrecord.repository.ClinicalNoteRepository;
import br.vivamais.saude.shared.exception.Exceptions.BusinessRuleException;
import org.springframework.stereotype.Service;

/** Observações clínicas. Só profissionais escrevem; o paciente lê as suas. */
@Service
public class ClinicalNoteService extends CategoryRecordService<ClinicalNote, ClinicalNoteDetails> {

    private static final int EXCERPT = 160;

    public ClinicalNoteService(ClinicalNoteRepository repository, RecordSupport support, RecordHeaderMapper headers,
                               RevisionHistory history) {
        super(RecordCategory.OBSERVACAO, repository, support, headers, history);
    }

    @Override
    protected ClinicalNote build(RecordInit init, ClinicalNoteDetails d) {
        if (init.source() == RecordSource.PACIENTE) {
            throw new BusinessRuleException("SOURCE_NOT_ALLOWED",
                    "Observação clínica só pode ser registrada por profissional ou unidade de saúde.");
        }
        return new ClinicalNote(init, d.content().trim());
    }

    @Override
    protected ClinicalNoteDetails toDetails(ClinicalNote r, boolean full) {
        String text = r.getContent();
        if (full) {
            return new ClinicalNoteDetails(text, null);
        }
        return new ClinicalNoteDetails(null, text.length() <= EXCERPT ? text : text.substring(0, EXCERPT) + "…");
    }
}
