package br.vivamais.saude.modules.healthrecord.repository;

import br.vivamais.saude.modules.healthrecord.entity.MedicationKind;
import br.vivamais.saude.modules.healthrecord.entity.MedicationRecord;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface MedicationRecordRepository extends HealthRecordRepository<MedicationRecord> {

    interface KindRow {
        UUID getId();

        MedicationKind getKind();
    }

    /** Tipo de cada medicamento da página, para a linha do tempo não misturar prescrito com declarado. */
    @Query("select m.id as id, m.kind as kind from MedicationRecord m where m.id in :ids")
    List<KindRow> findKinds(@Param("ids") Collection<UUID> ids);
}
