package br.vivamais.saude.modules.healthrecord.service;

import br.vivamais.saude.modules.healthrecord.dto.HealthRecordDtos.RevisionResponse;
import br.vivamais.saude.modules.healthrecord.entity.RecordData;
import br.vivamais.saude.modules.healthrecord.entity.RecordRevision;
import br.vivamais.saude.modules.healthrecord.entity.RevisionType;
import br.vivamais.saude.modules.healthrecord.repository.RecordRevisionRepository;
import br.vivamais.saude.modules.patient.service.PatientDirectory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/** Guarda e lê as versões anteriores. Chame {@link #keep} sempre antes de alterar o registro, na mesma transação. */
@Component
public class RevisionHistory {

    private final RecordRevisionRepository revisions;
    private final PatientDirectory directory;
    private final JsonMapper json;

    public RevisionHistory(RecordRevisionRepository revisions, PatientDirectory directory, JsonMapper json) {
        this.revisions = revisions;
        this.directory = directory;
        this.json = json;
    }

    public void keep(RecordData current, RevisionType type, UUID by, Instant now, String reason, Object previous) {
        revisions.save(new RecordRevision(current, type, by, now, reason, json.writeValueAsString(previous)));
    }

    public Page<RecordRevision> page(UUID recordId, int page, int size) {
        return revisions.findByRecordIdOrderByVersionDesc(recordId, PageRequest.of(page, size));
    }

    public List<RevisionResponse> toResponses(List<RecordRevision> list) {
        Map<UUID, String> names = directory.names(list.stream().map(RecordRevision::getChangedBy).collect(Collectors.toSet()));
        return list.stream().map(r -> new RevisionResponse(r.getVersion(), r.getType(), r.getChangedAt(),
                names.get(r.getChangedBy()), r.getReason(),
                json.readValue(r.getPrevious(), new TypeReference<Map<String, Object>>() { }))).toList();
    }
}
