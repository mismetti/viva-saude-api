package br.vivamais.saude.modules.privacy.service;

import br.vivamais.saude.modules.auth.entity.User;
import br.vivamais.saude.modules.auth.repository.UserRepository;
import br.vivamais.saude.modules.privacy.dto.AccessLogEntryResponse;
import br.vivamais.saude.modules.privacy.entity.AuditEvent;
import br.vivamais.saude.modules.privacy.mapper.AccessLogMapper;
import br.vivamais.saude.modules.privacy.repository.AuditEventRepository;
import br.vivamais.saude.shared.api.PageResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/** Direitos do titular (LGPD art. 18). Por ora: consultar quem acessou seus dados. */
@Service
public class PrivacyService {

    private final AuditEventRepository events;
    private final UserRepository users;
    private final AccessLogMapper mapper;

    public PrivacyService(AuditEventRepository events, UserRepository users, AccessLogMapper mapper) {
        this.events = events;
        this.users = users;
        this.mapper = mapper;
    }

    @Transactional(readOnly = true)
    public PageResponse<AccessLogEntryResponse> accessLog(UUID subjectId, int page, int size) {
        Page<AuditEvent> result = events.findBySubjectUserIdOrderByOccurredAtDesc(subjectId, PageRequest.of(page, size));
        Set<UUID> actorIds = result.getContent().stream().map(AuditEvent::getActorUserId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<UUID, String> names = users.findAllById(actorIds).stream()
                .collect(Collectors.toMap(User::getId, User::getFullName));
        return PageResponse.of(result, e -> mapper.toResponse(e, subjectId, names));
    }
}
