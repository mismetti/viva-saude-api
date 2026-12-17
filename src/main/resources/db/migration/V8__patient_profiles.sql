-- Cadastro do paciente: complementa a conta (users), que já guarda nome, nascimento, CPF, telefone e e-mail.
CREATE TABLE patient_profiles (
    user_id                        UUID         PRIMARY KEY REFERENCES users (id),
    cns                            VARCHAR(15),
    address_street                 VARCHAR(160),
    address_number                 VARCHAR(20),
    address_complement             VARCHAR(80),
    address_district               VARCHAR(120),
    address_city                   VARCHAR(120),
    address_state                  VARCHAR(2),
    address_zip                    VARCHAR(8),
    emergency_contact_name         VARCHAR(160),
    emergency_contact_relationship VARCHAR(60),
    emergency_contact_phone        VARCHAR(13),
    reference_unit_id              UUID         REFERENCES health_units (id),
    updated_at                     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT ck_patient_profiles_cns CHECK (cns ~ '^[0-9]{15}$'),
    CONSTRAINT ck_patient_profiles_zip CHECK (address_zip ~ '^[0-9]{8}$'),
    CONSTRAINT ck_patient_profiles_emergency CHECK ((emergency_contact_name IS NULL) = (emergency_contact_phone IS NULL))
);

CREATE UNIQUE INDEX ux_patient_profiles_cns ON patient_profiles (cns);
CREATE INDEX ix_patient_profiles_unit ON patient_profiles (reference_unit_id);

COMMENT ON COLUMN patient_profiles.cns IS 'Cartão Nacional de Saúde, só dígitos. Mascarado para terceiros.';
