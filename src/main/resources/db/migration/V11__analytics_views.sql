-- Estatísticas de saúde (LGPD arts. 6º, III, 12 e 13).
-- O módulo de indicadores lê SOMENTE estas views. Elas já saem generalizadas:
--   * sem nome, CPF, CNS, e-mail, telefone, endereço, nome de profissional nem texto livre;
--   * data do evento → mês; nascimento → faixa etária na data do evento; unidade → município;
--   * especialidade → categoria de serviço.
-- subject_id serve só para contar pessoas distintas (supressão de grupos pequenos) e nunca sai da API.
-- Entram apenas registros oficiais (profissional, unidade ou sistema externo), não excluídos e com mês conhecido.

CREATE FUNCTION analytics_age_band(birth DATE, at_date DATE) RETURNS VARCHAR
    LANGUAGE sql IMMUTABLE AS
$$
SELECT CASE
           WHEN birth IS NULL THEN 'NAO_INFORMADA'
           WHEN extract(YEAR FROM age(at_date, birth)) < 12 THEN '0-11'
           WHEN extract(YEAR FROM age(at_date, birth)) < 18 THEN '12-17'
           WHEN extract(YEAR FROM age(at_date, birth)) < 30 THEN '18-29'
           WHEN extract(YEAR FROM age(at_date, birth)) < 40 THEN '30-39'
           WHEN extract(YEAR FROM age(at_date, birth)) < 60 THEN '40-59'
           ELSE '60+'
       END
$$;

CREATE FUNCTION analytics_service_category(specialty VARCHAR, unit_type VARCHAR) RETURNS VARCHAR
    LANGUAGE sql IMMUTABLE AS
$$
SELECT CASE
           WHEN unit_type IN ('CAPS', 'CAPS_AD', 'CAPS_IJ')
               OR specialty ~* '(psico|psiqui|acolhimento|caps|sa[uú]de mental|grupo terap)' THEN 'SAUDE_MENTAL'
           WHEN specialty IS NULL OR specialty ~* '(cl[ií]nic|enfermagem|odonto|vacina|nutri|fam[ií]lia|pediatr)' THEN 'ATENCAO_BASICA'
           ELSE 'ESPECIALIDADES'
       END
$$;

CREATE VIEW analytics_encounters AS
SELECT r.patient_id                                         AS subject_id,
       date_trunc('month', r.event_date)::date              AS month,
       e.encounter_type,
       COALESCE(NULLIF(upper(left(trim(e.specialty), 1)) || substr(trim(e.specialty), 2), ''), 'Não informada') AS specialty,
       analytics_service_category(e.specialty, hu.unit_type) AS service_category,
       COALESCE(hu.municipality, 'Não informado')           AS municipality,
       analytics_age_band(u.birth_date, r.event_date)       AS age_band
FROM health_records r
         JOIN health_encounters e ON e.id = r.id
         JOIN users u ON u.id = r.patient_id
         LEFT JOIN health_units hu ON hu.id = r.health_unit_id
WHERE r.deleted_at IS NULL
  AND r.source <> 'PACIENTE'
  AND r.event_date_precision <> 'ANO';

CREATE VIEW analytics_referrals AS
SELECT r.patient_id                                          AS subject_id,
       date_trunc('month', r.event_date)::date               AS month,
       f.priority,
       f.status,
       COALESCE(NULLIF(upper(left(trim(f.specialty), 1)) || substr(trim(f.specialty), 2), ''), 'Não informada') AS specialty,
       analytics_service_category(f.specialty, dest.unit_type) AS service_category,
       COALESCE(origin.municipality, dest.municipality, 'Não informado') AS municipality,
       analytics_age_band(u.birth_date, r.event_date)        AS age_band
FROM health_records r
         JOIN health_referrals f ON f.id = r.id
         JOIN users u ON u.id = r.patient_id
         LEFT JOIN health_units origin ON origin.id = r.health_unit_id
         LEFT JOIN health_units dest ON dest.id = f.destination_unit_id
WHERE r.deleted_at IS NULL
  AND r.source <> 'PACIENTE'
  AND r.event_date_precision <> 'ANO';

COMMENT ON VIEW analytics_encounters IS 'Atendimentos generalizados para estatística. subject_id nunca sai da API.';
COMMENT ON VIEW analytics_referrals IS 'Encaminhamentos generalizados para estatística. subject_id nunca sai da API.';

CREATE INDEX ix_health_records_analytics ON health_records (category, event_date) WHERE deleted_at IS NULL;
