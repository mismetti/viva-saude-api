package br.vivamais.saude.shared.security;

import jakarta.servlet.http.HttpServletRequest;

/**
 * IP do cliente. Usa apenas o endereço da conexão: cabeçalhos como X-Forwarded-For podem ser forjados.
 * Atrás de um proxy reverso, configure {@code server.forward-headers-strategy=native} no ambiente.
 */
public final class ClientIp {

    private ClientIp() {
    }

    public static String of(HttpServletRequest request) {
        return request == null ? null : request.getRemoteAddr();
    }
}
