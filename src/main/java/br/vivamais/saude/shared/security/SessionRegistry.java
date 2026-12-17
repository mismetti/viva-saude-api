package br.vivamais.saude.shared.security;

import java.util.UUID;

/** Consulta se uma sessão de login continua válida. Implementado pelo módulo auth. */
public interface SessionRegistry {

    boolean isActive(UUID sessionId, UUID userId);
}
