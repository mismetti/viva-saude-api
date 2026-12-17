package br.vivamais.saude.modules.privacy.dto;

import br.vivamais.saude.modules.privacy.entity.AuditAction;
import br.vivamais.saude.modules.privacy.entity.AuditOutcome;

import java.time.Instant;

/** Linha de "Quem acessou seus dados" — sem IP nem detalhes internos. */
public record AccessLogEntryResponse(Instant when, String who, String actorRole, AuditAction action, AuditOutcome outcome) {
}
