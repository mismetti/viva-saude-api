-- Módulo 12: auditoria e privacidade (LGPD arts. 37 e 46).
-- Registro somente de inserção: quem fez o quê, sobre qual titular, e o resultado.
CREATE TABLE audit_events (
    id              UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    occurred_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    actor_user_id   UUID        REFERENCES users (id),
    actor_role      VARCHAR(20),
    action          VARCHAR(60) NOT NULL,
    resource_type   VARCHAR(60),
    resource_id     VARCHAR(80),
    -- Titular dos dados acessados: permite ao paciente ver "quem acessou meus dados".
    subject_user_id UUID        REFERENCES users (id),
    outcome         VARCHAR(20) NOT NULL CHECK (outcome IN ('SUCCESS', 'FAILURE', 'DENIED')),
    -- HMAC do IP com pimenta secreta: permite correlacionar sem guardar o IP em claro.
    ip_hash         VARCHAR(64),
    details         JSONB
);

CREATE INDEX ix_audit_events_subject ON audit_events (subject_user_id, occurred_at DESC);
CREATE INDEX ix_audit_events_actor ON audit_events (actor_user_id, occurred_at DESC);

CREATE FUNCTION audit_events_block_changes() RETURNS trigger
    LANGUAGE plpgsql AS
$$
BEGIN
    RAISE EXCEPTION 'audit_events é somente inserção';
END;
$$;

CREATE TRIGGER trg_audit_events_immutable
    BEFORE UPDATE OR DELETE ON audit_events
    FOR EACH ROW EXECUTE FUNCTION audit_events_block_changes();
