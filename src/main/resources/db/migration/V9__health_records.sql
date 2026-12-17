-- Prontuário pessoal longitudinal.
-- health_records guarda o que TODO registro precisa ter (origem, datas, responsável, verificação, fonte);
-- cada categoria tem a própria tabela, com o mesmo id, só com os campos específicos.
CREATE TABLE health_records (
    id                   UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    patient_id           UUID         NOT NULL REFERENCES users (id),
    category             VARCHAR(20)  NOT NULL CHECK (category IN ('CONDICAO', 'ALERGIA', 'MEDICAMENTO', 'VACINA', 'EXAME',
                                          'ATENDIMENTO', 'PROCEDIMENTO', 'ENCAMINHAMENTO', 'DOCUMENTO', 'OBSERVACAO')),
    title                VARCHAR(200) NOT NULL,
    notes                VARCHAR(2000),
    -- Quando aconteceu (event_date) e quando foi registrado (recorded_at) são coisas diferentes.
    event_date           DATE         NOT NULL,
    event_date_precision VARCHAR(5)   NOT NULL DEFAULT 'DIA' CHECK (event_date_precision IN ('DIA', 'MES', 'ANO')),
    recorded_at          TIMESTAMPTZ  NOT NULL DEFAULT now(),
    recorded_by          UUID         REFERENCES users (id),
    source               VARCHAR(20)  NOT NULL CHECK (source IN ('PACIENTE', 'PROFISSIONAL_SAUDE', 'SISTEMA_EXTERNO', 'UNIDADE_SAUDE')),
    information_source   VARCHAR(160) NOT NULL,
    external_id          VARCHAR(120),
    verification_status  VARCHAR(20)  NOT NULL CHECK (verification_status IN ('NAO_VERIFICADO', 'AGUARDANDO', 'VERIFICADO')),
    verified_by          UUID         REFERENCES users (id),
    verified_at          TIMESTAMPTZ,
    health_unit_id       UUID         REFERENCES health_units (id),
    encounter_id         UUID,
    CONSTRAINT ux_health_records_id_patient UNIQUE (id, patient_id),
    -- O atendimento de origem é sempre do mesmo paciente.
    CONSTRAINT fk_health_records_encounter FOREIGN KEY (encounter_id, patient_id) REFERENCES health_records (id, patient_id),
    CONSTRAINT ck_health_records_recorder CHECK (source NOT IN ('PACIENTE', 'PROFISSIONAL_SAUDE') OR recorded_by IS NOT NULL),
    CONSTRAINT ck_health_records_unit CHECK (source <> 'UNIDADE_SAUDE' OR health_unit_id IS NOT NULL),
    CONSTRAINT ck_health_records_verified CHECK ((verification_status = 'VERIFICADO') = (verified_at IS NOT NULL))
);

CREATE INDEX ix_health_records_timeline ON health_records (patient_id, event_date DESC, recorded_at DESC, id);
CREATE INDEX ix_health_records_category ON health_records (patient_id, category, event_date DESC);
CREATE INDEX ix_health_records_encounter ON health_records (encounter_id) WHERE encounter_id IS NOT NULL;
-- Importar duas vezes o mesmo registro externo não duplica o histórico.
CREATE UNIQUE INDEX ux_health_records_external ON health_records (information_source, external_id) WHERE external_id IS NOT NULL;

COMMENT ON TABLE health_records IS 'Ausência de registro não significa ausência do evento (ex.: vacina aplicada e não registrada).';

-- A procedência de um registro não muda depois de criada (só o status de verificação).
CREATE FUNCTION health_records_protect_provenance() RETURNS trigger
    LANGUAGE plpgsql AS
$$
BEGIN
    IF (NEW.id, NEW.patient_id, NEW.category, NEW.source, NEW.information_source, NEW.external_id, NEW.recorded_at, NEW.recorded_by)
        IS DISTINCT FROM
       (OLD.id, OLD.patient_id, OLD.category, OLD.source, OLD.information_source, OLD.external_id, OLD.recorded_at, OLD.recorded_by) THEN
        RAISE EXCEPTION 'a procedência de um registro de saúde é imutável' USING ERRCODE = 'check_violation';
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_health_records_provenance
    BEFORE UPDATE ON health_records
    FOR EACH ROW EXECUTE FUNCTION health_records_protect_provenance();

-- 1. Condições de saúde e diagnósticos
CREATE TABLE health_conditions (
    id              UUID        PRIMARY KEY REFERENCES health_records (id) ON DELETE CASCADE,
    kind            VARCHAR(20) NOT NULL CHECK (kind IN ('CONDICAO', 'DIAGNOSTICO')),
    cid10           VARCHAR(6),
    clinical_status VARCHAR(20) NOT NULL CHECK (clinical_status IN ('ATIVA', 'EM_INVESTIGACAO', 'RESOLVIDA')),
    resolved_on     DATE
);

-- 2. Alergias
CREATE TABLE health_allergies (
    id            UUID        PRIMARY KEY REFERENCES health_records (id) ON DELETE CASCADE,
    allergen_type VARCHAR(20) NOT NULL CHECK (allergen_type IN ('MEDICAMENTO', 'ALIMENTO', 'AMBIENTAL', 'OUTRO')),
    severity      VARCHAR(20) NOT NULL CHECK (severity IN ('LEVE', 'MODERADA', 'GRAVE', 'NAO_INFORMADA')),
    reaction      VARCHAR(500)
);

-- 3. Medicamentos. Prescrever, dispensar, administrar e declarar são fatos distintos: nunca um vira o outro.
CREATE TABLE health_medications (
    id                 UUID        PRIMARY KEY REFERENCES health_records (id) ON DELETE CASCADE,
    kind               VARCHAR(20) NOT NULL CHECK (kind IN ('PRESCRITO', 'DISPENSADO', 'ADMINISTRADO', 'DECLARADO_PACIENTE')),
    dosage             VARCHAR(120),
    frequency          VARCHAR(120),
    route              VARCHAR(60),
    start_date         DATE,
    end_date           DATE,
    -- Só para prescrito e declarado: retirar ou receber uma dose não prova uso contínuo.
    use_status         VARCHAR(20) CHECK (use_status IN ('EM_USO', 'FINALIZADO', 'INTERROMPIDO', 'NAO_INFORMADO')),
    prescriber_name    VARCHAR(160),
    quantity_dispensed VARCHAR(60),
    -- Prescrição que originou a dispensação ou a administração.
    prescription_id    UUID        REFERENCES health_medications (id),
    CONSTRAINT ck_medications_period CHECK (end_date >= start_date),
    CONSTRAINT ck_medications_use CHECK ((kind IN ('PRESCRITO', 'DECLARADO_PACIENTE')) = (use_status IS NOT NULL)),
    CONSTRAINT ck_medications_quantity CHECK (quantity_dispensed IS NULL OR kind = 'DISPENSADO'),
    CONSTRAINT ck_medications_prescription CHECK (prescription_id IS NULL OR kind IN ('DISPENSADO', 'ADMINISTRADO'))
);
CREATE INDEX ix_health_medications_prescription ON health_medications (prescription_id) WHERE prescription_id IS NOT NULL;

-- O que o paciente informa é sempre "declarado"; profissional ou unidade nunca registra como seu algo apenas declarado.
CREATE FUNCTION health_medications_check_source() RETURNS trigger
    LANGUAGE plpgsql AS
$$
DECLARE
    record_source VARCHAR(20);
BEGIN
    SELECT source INTO record_source FROM health_records WHERE id = NEW.id;
    IF (record_source = 'PACIENTE' AND NEW.kind <> 'DECLARADO_PACIENTE')
        OR (record_source IN ('PROFISSIONAL_SAUDE', 'UNIDADE_SAUDE') AND NEW.kind = 'DECLARADO_PACIENTE') THEN
        RAISE EXCEPTION 'tipo de medicamento incompatível com a origem do registro' USING ERRCODE = 'check_violation';
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_health_medications_source
    BEFORE INSERT OR UPDATE ON health_medications
    FOR EACH ROW EXECUTE FUNCTION health_medications_check_source();

-- 4. Vacinas recebidas. Não existe "vacina não tomada" aqui: só o que foi registrado.
CREATE TABLE health_vaccinations (
    id           UUID PRIMARY KEY REFERENCES health_records (id) ON DELETE CASCADE,
    dose         VARCHAR(60),
    lot          VARCHAR(60),
    manufacturer VARCHAR(120)
);

-- 5. Exames
CREATE TABLE health_exams (
    id         UUID        PRIMARY KEY REFERENCES health_records (id) ON DELETE CASCADE,
    status     VARCHAR(20) NOT NULL CHECK (status IN ('SOLICITADO', 'EM_ANALISE', 'DISPONIVEL')),
    laboratory VARCHAR(160),
    report     TEXT
);
CREATE TABLE health_exam_parameters (
    exam_id         UUID         NOT NULL REFERENCES health_exams (id) ON DELETE CASCADE,
    position        INTEGER      NOT NULL,
    name            VARCHAR(120) NOT NULL,
    result_value    VARCHAR(120) NOT NULL,
    unit            VARCHAR(40),
    reference_range VARCHAR(120),
    PRIMARY KEY (exam_id, position)
);

-- 6. Consultas e atendimentos
CREATE TABLE health_encounters (
    id                UUID        PRIMARY KEY REFERENCES health_records (id) ON DELETE CASCADE,
    encounter_type    VARCHAR(20) NOT NULL CHECK (encounter_type IN ('CONSULTA', 'TELECONSULTA', 'URGENCIA', 'INTERNACAO', 'VISITA_DOMICILIAR', 'OUTRO')),
    specialty         VARCHAR(120),
    professional_name VARCHAR(160),
    summary           TEXT
);

-- 7. Procedimentos médicos
CREATE TABLE health_procedures (
    id                UUID PRIMARY KEY REFERENCES health_records (id) ON DELETE CASCADE,
    sigtap_code       VARCHAR(10) CHECK (sigtap_code ~ '^[0-9]{10}$'),
    professional_name VARCHAR(160),
    outcome           VARCHAR(1000)
);

-- 8. Encaminhamentos
CREATE TABLE health_referrals (
    id                  UUID         PRIMARY KEY REFERENCES health_records (id) ON DELETE CASCADE,
    specialty           VARCHAR(120) NOT NULL,
    priority            VARCHAR(20)  NOT NULL CHECK (priority IN ('ROTINA', 'PRIORITARIO', 'URGENTE')),
    status              VARCHAR(20)  NOT NULL CHECK (status IN ('SOLICITADO', 'AGENDADO', 'CONCLUIDO', 'CANCELADO')),
    reason              VARCHAR(1000),
    destination_unit_id UUID         REFERENCES health_units (id)
);

-- 9. Documentos clínicos. O arquivo fica em tabela separada: listar documentos nunca carrega o conteúdo.
CREATE TABLE health_documents (
    id            UUID         PRIMARY KEY REFERENCES health_records (id) ON DELETE CASCADE,
    document_type VARCHAR(20)  NOT NULL CHECK (document_type IN ('LAUDO', 'RECEITA', 'ATESTADO', 'RELATORIO', 'EXAME', 'ENCAMINHAMENTO', 'OUTRO')),
    file_name     VARCHAR(160) NOT NULL,
    content_type  VARCHAR(60)  NOT NULL CHECK (content_type IN ('application/pdf', 'image/jpeg', 'image/png')),
    size_bytes    BIGINT       NOT NULL CHECK (size_bytes BETWEEN 1 AND 10485760),
    sha256        VARCHAR(64)  NOT NULL
);
CREATE TABLE health_document_contents (
    document_id UUID  PRIMARY KEY REFERENCES health_documents (id) ON DELETE CASCADE,
    content     BYTEA NOT NULL
);

-- 10. Observações clínicas
CREATE TABLE health_clinical_notes (
    id      UUID PRIMARY KEY REFERENCES health_records (id) ON DELETE CASCADE,
    content TEXT NOT NULL
);
