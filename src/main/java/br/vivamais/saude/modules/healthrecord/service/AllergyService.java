package br.vivamais.saude.modules.healthrecord.service;

import br.vivamais.saude.modules.healthrecord.dto.CategoryDetails.AllergyDetails;
import br.vivamais.saude.modules.healthrecord.dto.HealthRecordDtos.HealthRecordResponse;
import br.vivamais.saude.modules.healthrecord.dto.HealthRecordDtos.HistoryPage;
import br.vivamais.saude.modules.healthrecord.dto.HealthRecordDtos.RecordFilter;
import br.vivamais.saude.modules.healthrecord.entity.AllergenType;
import br.vivamais.saude.modules.healthrecord.entity.Allergy;
import br.vivamais.saude.modules.healthrecord.entity.AllergySeverity;
import br.vivamais.saude.modules.healthrecord.entity.RecordCategory;
import br.vivamais.saude.modules.healthrecord.entity.RecordInit;
import br.vivamais.saude.modules.healthrecord.mapper.RecordHeaderMapper;
import br.vivamais.saude.modules.healthrecord.repository.AllergyRepository;
import br.vivamais.saude.modules.healthrecord.repository.RecordSpecs;
import br.vivamais.saude.shared.security.CurrentUser;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;

import java.util.UUID;

import static br.vivamais.saude.modules.healthrecord.service.RecordSupport.clean;

/** Alergias. */
@Service
public class AllergyService extends CategoryRecordService<Allergy, AllergyDetails> {

    public AllergyService(AllergyRepository repository, RecordSupport support, RecordHeaderMapper headers,
                          RevisionHistory history) {
        super(RecordCategory.ALERGIA, repository, support, headers, history);
    }

    public HistoryPage<HealthRecordResponse<AllergyDetails>> list(CurrentUser user, UUID patientId, RecordFilter filter,
            AllergenType allergenType, AllergySeverity severity, int page, int size) {
        Specification<Allergy> extra = RecordSpecs.<Allergy>equal("allergenType", allergenType)
                .and(RecordSpecs.equal("severity", severity));
        return search(user, patientId, filter, extra, page, size);
    }

    @Override
    protected Allergy build(RecordInit init, AllergyDetails d) {
        AllergySeverity severity = d.severity() == null ? AllergySeverity.NAO_INFORMADA : d.severity();
        return new Allergy(init, d.allergenType(), severity, clean(d.reaction()));
    }

    @Override
    protected AllergyDetails toDetails(Allergy r, boolean full) {
        return new AllergyDetails(r.getAllergenType(), r.getSeverity(), r.getReaction());
    }
}
