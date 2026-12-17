package br.vivamais.saude.modules.healthrecord.service;

import br.vivamais.saude.modules.healthrecord.dto.CategoryDetails.VaccinationDetails;
import br.vivamais.saude.modules.healthrecord.entity.RecordCategory;
import br.vivamais.saude.modules.healthrecord.entity.RecordInit;
import br.vivamais.saude.modules.healthrecord.entity.VaccinationRecord;
import br.vivamais.saude.modules.healthrecord.mapper.RecordHeaderMapper;
import br.vivamais.saude.modules.healthrecord.repository.VaccinationRecordRepository;
import org.springframework.stereotype.Service;

import static br.vivamais.saude.modules.healthrecord.service.RecordSupport.clean;

/**
 * Vacinas recebidas. Devolve só o que foi registrado, sempre com o aviso: não existe aqui "vacina em atraso"
 * nem "não vacinado", porque a falta de registro não permite essa conclusão.
 */
@Service
public class VaccinationService extends CategoryRecordService<VaccinationRecord, VaccinationDetails> {

    public VaccinationService(VaccinationRecordRepository repository, RecordSupport support, RecordHeaderMapper headers,
                              RevisionHistory history) {
        super(RecordCategory.VACINA, repository, support, headers, history);
    }

    @Override
    protected VaccinationRecord build(RecordInit init, VaccinationDetails d) {
        return new VaccinationRecord(init, clean(d.dose()), clean(d.lot()), clean(d.manufacturer()));
    }

    @Override
    protected VaccinationDetails toDetails(VaccinationRecord r, boolean full) {
        return new VaccinationDetails(r.getDose(), r.getLot(), r.getManufacturer());
    }

    @Override
    protected String notice() {
        return RecordSupport.VACCINE_NOTICE;
    }
}
