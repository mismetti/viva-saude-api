package br.vivamais.saude.modules.healthrecord.service;

import br.vivamais.saude.modules.healthrecord.dto.CategoryDetails.ReferralDetails;
import br.vivamais.saude.modules.healthrecord.dto.HealthRecordDtos.HealthRecordResponse;
import br.vivamais.saude.modules.healthrecord.dto.HealthRecordDtos.HistoryPage;
import br.vivamais.saude.modules.healthrecord.dto.HealthRecordDtos.RecordFilter;
import br.vivamais.saude.modules.healthrecord.entity.RecordCategory;
import br.vivamais.saude.modules.healthrecord.entity.RecordInit;
import br.vivamais.saude.modules.healthrecord.entity.Referral;
import br.vivamais.saude.modules.healthrecord.entity.ReferralPriority;
import br.vivamais.saude.modules.healthrecord.entity.ReferralStatus;
import br.vivamais.saude.modules.healthrecord.mapper.RecordHeaderMapper;
import br.vivamais.saude.modules.healthrecord.repository.RecordSpecs;
import br.vivamais.saude.modules.healthrecord.repository.ReferralRepository;
import br.vivamais.saude.shared.security.CurrentUser;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;

import java.util.UUID;

import static br.vivamais.saude.modules.healthrecord.service.RecordSupport.clean;

/** Encaminhamentos. */
@Service
public class ReferralService extends CategoryRecordService<Referral, ReferralDetails> {

    public ReferralService(ReferralRepository repository, RecordSupport support, RecordHeaderMapper headers,
                           RevisionHistory history) {
        super(RecordCategory.ENCAMINHAMENTO, repository, support, headers, history);
    }

    public HistoryPage<HealthRecordResponse<ReferralDetails>> list(CurrentUser user, UUID patientId, RecordFilter filter,
            ReferralPriority priority, ReferralStatus status, int page, int size) {
        Specification<Referral> extra = RecordSpecs.<Referral>equal("priority", priority)
                .and(RecordSpecs.equal("status", status));
        return search(user, patientId, filter, extra, page, size);
    }

    @Override
    protected Referral build(RecordInit init, ReferralDetails d) {
        if (d.destinationUnitId() != null) {
            support.requireUnit(d.destinationUnitId());
        }
        return new Referral(init, d.specialty().trim(), d.priority(), d.status(), clean(d.reason()), d.destinationUnitId());
    }

    @Override
    protected ReferralDetails toDetails(Referral r, boolean full) {
        return new ReferralDetails(r.getSpecialty(), r.getPriority(), r.getStatus(), r.getReason(), r.getDestinationUnitId());
    }
}
