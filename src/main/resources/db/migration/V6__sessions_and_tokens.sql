-- Sessões de login, refresh tokens rotativos e tokens de redefinição de senha.
-- Nenhum token é guardado em claro: só o hash SHA-256 (hex).

-- Uma sessão por login. O access token (JWT) carrega o id da sessão (claim "sid"):
-- revogar a sessão invalida na hora o access token e todos os refresh tokens dela.
CREATE TABLE user_sessions (
    id             UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id        UUID        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    created_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    last_used_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    -- Limite absoluto: depois disso é preciso fazer login de novo, mesmo renovando.
    expires_at     TIMESTAMPTZ NOT NULL,
    revoked_at     TIMESTAMPTZ,
    revoked_reason VARCHAR(40),
    ip_hash        VARCHAR(64)
);

CREATE INDEX ix_user_sessions_user_open ON user_sessions (user_id) WHERE revoked_at IS NULL;
CREATE INDEX ix_user_sessions_expires ON user_sessions (expires_at);

-- Refresh tokens de uso único (rotação). Reapresentar um token já usado indica roubo:
-- a sessão inteira é revogada.
CREATE TABLE refresh_tokens (
    id         UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    session_id UUID        NOT NULL REFERENCES user_sessions (id) ON DELETE CASCADE,
    token_hash VARCHAR(64) NOT NULL,
    issued_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    expires_at TIMESTAMPTZ NOT NULL,
    used_at    TIMESTAMPTZ
);

CREATE UNIQUE INDEX ux_refresh_tokens_hash ON refresh_tokens (token_hash);
CREATE INDEX ix_refresh_tokens_session ON refresh_tokens (session_id);

-- Redefinição de senha (RESET) e convite para conta criada por administrador (INVITATION).
CREATE TABLE password_reset_tokens (
    id         UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id    UUID        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    token_hash VARCHAR(64) NOT NULL,
    purpose    VARCHAR(20) NOT NULL CHECK (purpose IN ('RESET', 'INVITATION')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    expires_at TIMESTAMPTZ NOT NULL,
    used_at    TIMESTAMPTZ
);

CREATE UNIQUE INDEX ux_password_reset_tokens_hash ON password_reset_tokens (token_hash);
CREATE INDEX ix_password_reset_tokens_user ON password_reset_tokens (user_id) WHERE used_at IS NULL;
