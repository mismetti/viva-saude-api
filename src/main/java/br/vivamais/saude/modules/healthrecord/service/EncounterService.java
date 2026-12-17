package br.vivamais.saude.modules.healthrecord.service;

import br.vivamais.saude.modules.healthrecord.dto.CategoryDetails.EncounterDetails;
import br.vivamais.saude.modules.healthrecord.dto.HealthRecordDtos.HealthRecordResponse;
import br.vivamais.saude.modules.healthrecord.dto.HealthRecordDtos.HistoryPage;
import br.vivamais.saude.modules.healthrecord.dto.HealthRecordDtos.RecordFilter;
import br.vivamais.saude.modules.healthrecord.entity.Encounter;
import br.vivamais.saude.modules.healthrecord.entity.EncounterType;
import br.vivamais.saude.modules.healthrecord.entity.RecordCategory;
import br.vivamais.saude.modules.healthrecord.entity.RecordInit;
import br.vivamais.saude.modules.healthrecord.mapper.RecordHeaderMapper;
import br.vivamais.saude.modules.healthrecord.repository.EncounterRepository;
import br.vivamais.saude.modules.healthrecord.repository.RecordSpecs;
import br.vivamais.saude.shared.security.CurrentUser;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;

import java.util.UUID;

import static br.vivamais.saude.modules.healthrecord.service.RecordSupport.clean;

/** Consultas e atendimentos já realizados. O resumo só sai na consulta individual. */
@Service
public class EncounterService extends CategoryRecordService<Encounter, EncounterDetails> {

    public EncounterService(EncounterRepository repository, RecordSupport support, RecordHeaderMapper headers,
                            RevisionHistory history) {
        super(RecordCategory.ATENDIMENTO, repository, support, headers, history);
    }

    public HistoryPage<HealthRecordResponse<EncounterDetails>> list(CurrentUser user, UUID patientId, RecordFilter filter,
            EncounterType type, int page, int size) {
        Specification<Encounter> extra = RecordSpecs.<Encounter>equal("type", type);
        return search(user, patientId, filter, extra, page, size);
    }

    @Override
    protected Encounter build(RecordInit init, EncounterDetails d) {
        return new Encounter(init, d.type(), clean(d.specialty()), clean(d.professionalName()), clean(d.summary()));
    }

    @Override
    protected EncounterDetails toDetails(Encounter r, boolean full) {
        return new EncounterDetails(r.getType(), r.getSpecialty(), r.getProfessionalName(), full ? r.getSummary() : null);
    }
}
