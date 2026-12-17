-- Correção e exclusão de registros do prontuário, sem perder rastreabilidade.
-- Corrigir guarda a versão anterior; excluir é lógico (o registro some das consultas, mas não é apagado).
ALTER TABLE health_records
    ADD COLUMN version         BIGINT NOT NULL DEFAULT 0,
    ADD COLUMN corrected_at    TIMESTAMPTZ,
    ADD COLUMN deleted_at      TIMESTAMPTZ,
    ADD COLUMN deleted_by      UUID REFERENCES users (id),
    ADD COLUMN deletion_reason VARCHAR(500),
    ADD CONSTRAINT ck_health_records_deletion CHECK (
        (deleted_at IS NULL) = (deleted_by IS NULL) AND (deleted_at IS NULL) = (deletion_reason IS NULL));

CREATE TABLE health_record_revisions (
    id          UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    record_id   UUID         NOT NULL REFERENCES health_records (id),
    -- Versão que existia ANTES da mudança; "previous" é o conteúdo dela.
    version     BIGINT       NOT NULL,
    change_type VARCHAR(20)  NOT NULL CHECK (change_type IN ('CORRECAO', 'VERIFICACAO', 'EXCLUSAO')),
    changed_at  TIMESTAMPTZ  NOT NULL,
    changed_by  UUID         NOT NULL REFERENCES users (id),
    reason      VARCHAR(500),
    previous    JSONB        NOT NULL,
    CONSTRAINT ux_health_record_revisions UNIQUE (record_id, version),
    CONSTRAINT ck_health_record_revisions_reason CHECK (change_type = 'VERIFICACAO' OR reason IS NOT NULL)
);

CREATE FUNCTION health_record_revisions_block_changes() RETURNS trigger
    LANGUAGE plpgsql AS
$$
BEGIN
    RAISE EXCEPTION 'health_record_revisions é somente inserção';
END;
$$;

CREATE TRIGGER trg_health_record_revisions_immutable
    BEFORE UPDATE OR DELETE ON health_record_revisions
    FOR EACH ROW EXECUTE FUNCTION health_record_revisions_block_changes();

-- Além da procedência, um registro excluído também não muda mais.
CREATE OR REPLACE FUNCTION health_records_protect_provenance() RETURNS trigger
    LANGUAGE plpgsql AS
$$
BEGIN
    IF OLD.deleted_at IS NOT NULL THEN
        RAISE EXCEPTION 'registro de saúde excluído é imutável' USING ERRCODE = 'check_violation';
    END IF;
    IF (NEW.id, NEW.patient_id, NEW.category, NEW.source, NEW.information_source, NEW.external_id, NEW.recorded_at, NEW.recorded_by)
        IS DISTINCT FROM
       (OLD.id, OLD.patient_id, OLD.category, OLD.source, OLD.information_source, OLD.external_id, OLD.recorded_at, OLD.recorded_by) THEN
        RAISE EXCEPTION 'a procedência de um registro de saúde é imutável' USING ERRCODE = 'check_violation';
    END IF;
    RETURN NEW;
END;
$$;

-- Corrigir não transforma prescrito em dispensado, administrado ou declarado.
CREATE FUNCTION health_medications_protect_kind() RETURNS trigger
    LANGUAGE plpgsql AS
$$
BEGIN
    RAISE EXCEPTION 'o tipo do medicamento é imutável' USING ERRCODE = 'check_violation';
END;
$$;

CREATE TRIGGER trg_health_medications_kind
    BEFORE UPDATE ON health_medications
    FOR EACH ROW WHEN (NEW.kind <> OLD.kind) EXECUTE FUNCTION health_medications_protect_kind();
