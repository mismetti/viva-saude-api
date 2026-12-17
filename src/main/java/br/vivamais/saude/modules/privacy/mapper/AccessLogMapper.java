package br.vivamais.saude.modules.privacy.mapper;

import br.vivamais.saude.modules.privacy.dto.AccessLogEntryResponse;
import br.vivamais.saude.modules.privacy.entity.AuditEvent;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.UUID;

@Component
public class AccessLogMapper {

    /**
     * @param viewerId  quem está consultando (o próprio titular)
     * @param actorNames nomes dos autores dos eventos, por id
     */
    public AccessLogEntryResponse toResponse(AuditEvent e, UUID viewerId, Map<UUID, String> actorNames) {
        String who;
        if (e.getActorUserId() == null) {
            who = "Tentativa não identificada";
        } else if (e.getActorUserId().equals(viewerId)) {
            who = "Você";
        } else {
            who = actorNames.getOrDefault(e.getActorUserId(), "Profissional da rede");
        }
        return new AccessLogEntryResponse(e.getOccurredAt(), who, e.getActorRole(), e.getAction(), e.getOutcome());
    }
}
