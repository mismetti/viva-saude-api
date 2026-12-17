package br.vivamais.saude.modules.privacy.service;

import br.vivamais.saude.modules.privacy.entity.AuditAction;
import br.vivamais.saude.modules.privacy.entity.AuditEvent;
import br.vivamais.saude.modules.privacy.entity.AuditOutcome;
import br.vivamais.saude.modules.privacy.repository.AuditEventRepository;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Registra eventos de auditoria em transação própria: o registro permanece
 * mesmo quando a operação auditada falha (ex.: tentativa de login recusada).
 */
@Service
public class AuditService {

    private final AuditEventRepository repository;
    private final IpHasher ipHasher;
    private final Clock clock;
    private final JsonMapper json;

    private ObjectProvider<AuditService> selfProvider;

    public AuditService(AuditEventRepository repository, IpHasher ipHasher, Clock clock, JsonMapper json) {
        this.repository = repository;
        this.ipHasher = ipHasher;
        this.clock = clock;
        this.json = json;
    }

    @Autowired
    void setSelfProvider(@Lazy ObjectProvider<AuditService> selfProvider) {
        this.selfProvider = selfProvider;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(AuditEntry e) {
        repository.save(new AuditEvent(clock.instant(), e.actorId, e.actorRole, e.action, e.resourceType, e.resourceId,
                e.subjectId, e.outcome, ipHasher.hash(e.ip), e.details.isEmpty() ? null : json.writeValueAsString(e.details)));
    }

    /**
     * Registra só depois que a transação atual confirmar. Use quando o evento cita um registro criado
     * nesta mesma transação (ex.: o usuário recém-cadastrado), que ainda não existe para a transação própria
     * da auditoria. Sem transação ativa, registra na hora.
     */
    public void recordAfterCommit(AuditEntry e) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            self().record(e);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                self().record(e);
            }
        });
    }

    /** Proxy transacional de si mesmo (para {@code REQUIRES_NEW} valer também no afterCommit). */
    private AuditService self() {
        return selfProvider == null ? this : selfProvider.getObject();
    }

    /** Construtor fluente de um evento. Não coloque dados de saúde em {@code detail}. */
    public static final class AuditEntry {
        private final AuditAction action;
        private final AuditOutcome outcome;
        private UUID actorId;
        private String actorRole;
        private UUID subjectId;
        private String resourceType;
        private String resourceId;
        private String ip;
        private final Map<String, Object> details = new LinkedHashMap<>();

        private AuditEntry(AuditAction action, AuditOutcome outcome) {
            this.action = action;
            this.outcome = outcome;
        }

        public static AuditEntry of(AuditAction action, AuditOutcome outcome) {
            return new AuditEntry(action, outcome);
        }

        public AuditEntry actor(UUID id, String role) {
            this.actorId = id;
            this.actorRole = role;
            return this;
        }

        public AuditEntry subject(UUID id) {
            this.subjectId = id;
            return this;
        }

        public AuditEntry resource(String type, String id) {
            this.resourceType = type;
            this.resourceId = id;
            return this;
        }

        public AuditEntry ip(String ip) {
            this.ip = ip;
            return this;
        }

        public AuditEntry detail(String key, Object value) {
            this.details.put(key, value);
            return this;
        }

        public AuditAction action() { return action; }
        public AuditOutcome outcome() { return outcome; }
        public UUID actorId() { return actorId; }
        public UUID subjectId() { return subjectId; }
    }
}
