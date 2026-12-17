-- Módulo de usuários: perfis de acesso em português, dados pessoais e proteção contra força bruta.

-- 1. Perfis: PATIENT/PROFESSIONAL/MANAGER passam a PACIENTE/PROFISSIONAL_SAUDE/GESTOR.
ALTER TABLE users DROP CONSTRAINT IF EXISTS users_role_check;
UPDATE users
SET role = CASE role
               WHEN 'PATIENT' THEN 'PACIENTE'
               WHEN 'PROFESSIONAL' THEN 'PROFISSIONAL_SAUDE'
               WHEN 'MANAGER' THEN 'GESTOR'
               ELSE role
           END;
ALTER TABLE users
    ADD CONSTRAINT ck_users_role CHECK (role IN ('PACIENTE', 'PROFISSIONAL_SAUDE', 'GESTOR', 'ADMIN'));

-- 2. Dados pessoais. CPF guardado só com dígitos; obrigatório no cadastro pela API,
--    mas anulável no banco para não quebrar contas criadas antes desta migração.
ALTER TABLE users
    ADD COLUMN cpf                   VARCHAR(11),
    ADD COLUMN phone                 VARCHAR(13),
    ADD COLUMN birth_date            DATE,
    ADD COLUMN terms_accepted_at     TIMESTAMPTZ,
    ADD COLUMN password_changed_at   TIMESTAMPTZ,
    ADD COLUMN last_login_at         TIMESTAMPTZ,
    -- Bloqueio temporário após tentativas de login erradas seguidas.
    ADD COLUMN failed_login_attempts INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN locked_until          TIMESTAMPTZ;

ALTER TABLE users
    ADD CONSTRAINT ck_users_cpf_digits CHECK (cpf ~ '^[0-9]{11}$'),
    ADD CONSTRAINT ck_users_phone_digits CHECK (phone ~ '^[0-9]{10,13}$'),
    ADD CONSTRAINT ck_users_failed_attempts CHECK (failed_login_attempts >= 0);

CREATE UNIQUE INDEX ux_users_cpf ON users (cpf);
CREATE INDEX ix_users_role_active ON users (role, active);

COMMENT ON COLUMN users.cpf IS 'Somente dígitos. Nunca sai da API sem máscara.';
