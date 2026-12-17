-- Autorização de atendimento: qual profissional pode ver dados de qual paciente, e até quando.
-- É a base da regra "profissional só acessa informações autorizadas para atendimento".
CREATE TABLE care_access_grants (
    id              UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    patient_id      UUID         NOT NULL REFERENCES users (id),
    professional_id UUID         NOT NULL REFERENCES users (id),
    reason          VARCHAR(200) NOT NULL,
    granted_by      UUID         REFERENCES users (id),
    granted_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    expires_at      TIMESTAMPTZ,
    revoked_at      TIMESTAMPTZ,
    revoked_by      UUID         REFERENCES users (id),
    CONSTRAINT ck_care_access_distinct CHECK (patient_id <> professional_id),
    CONSTRAINT ck_care_access_expiry CHECK (expires_at IS NULL OR expires_at > granted_at)
);

-- No máximo uma autorização em aberto por par paciente/profissional.
CREATE UNIQUE INDEX ux_care_access_open ON care_access_grants (patient_id, professional_id) WHERE revoked_at IS NULL;
CREATE INDEX ix_care_access_professional ON care_access_grants (professional_id) WHERE revoked_at IS NULL;
