package br.vivamais.saude.modules.auth.entity;

/** Motivo gravado em {@code user_sessions.revoked_reason}. */
public enum SessionRevocationReason {
    LOGOUT,
    LOGOUT_ALL,
    PASSWORD_CHANGED,
    PASSWORD_RESET,
    REFRESH_TOKEN_REUSE,
    ACCOUNT_DEACTIVATED,
    ROLE_CHANGED
}
