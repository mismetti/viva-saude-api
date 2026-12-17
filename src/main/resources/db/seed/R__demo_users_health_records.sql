-- Prontuário FICTÍCIO da Marina (somente perfil "local"), com as quatro origens e os quatro tipos de medicamento.
-- O nome começa com "demo_users_" para rodar depois de R__demo_users (ordem alfabética do Flyway).
INSERT INTO patient_profiles (user_id, cns, address_street, address_number, address_district, address_city, address_state,
                              address_zip, emergency_contact_name, emergency_contact_relationship, emergency_contact_phone, reference_unit_id)
VALUES ('11111111-1111-1111-1111-111111111111', '700000000000005', 'Rua Fictícia', '10', 'Vila Nova', 'Recife', 'PE',
        '50000000', 'Pedro Alves', 'Irmão', '81966665555', 'a0000000-0000-0000-0000-000000000001')
ON CONFLICT DO NOTHING;

INSERT INTO health_records (id, patient_id, category, title, event_date, event_date_precision, recorded_by, source, information_source,
                            external_id, verification_status, verified_by, verified_at, health_unit_id, encounter_id)
SELECT v.id::uuid, '11111111-1111-1111-1111-111111111111', v.category, v.title, v.event_date::date, v.prec, v.recorded_by::uuid, v.source,
       v.info, v.external_id, v.verification, v.verified_by::uuid, CASE WHEN v.verification = 'VERIFICADO' THEN now() END, v.unit::uuid, v.encounter::uuid
FROM (VALUES
    ('b0000000-0000-0000-0000-000000000001', 'ATENDIMENTO', 'Consulta de rotina', '2026-05-12', 'DIA', '22222222-2222-2222-2222-222222222222', 'PROFISSIONAL_SAUDE', 'Dra. Ana Ribeiro', NULL, 'VERIFICADO', '22222222-2222-2222-2222-222222222222', 'a0000000-0000-0000-0000-000000000001', NULL),
    ('b0000000-0000-0000-0000-000000000002', 'CONDICAO', 'Hipertensão arterial', '2026-05-12', 'DIA', '22222222-2222-2222-2222-222222222222', 'PROFISSIONAL_SAUDE', 'Dra. Ana Ribeiro', NULL, 'VERIFICADO', '22222222-2222-2222-2222-222222222222', NULL, 'b0000000-0000-0000-0000-000000000001'),
    ('b0000000-0000-0000-0000-000000000003', 'ALERGIA', 'Dipirona', '2010-01-01', 'ANO', '11111111-1111-1111-1111-111111111111', 'PACIENTE', 'Informado pelo paciente', NULL, 'NAO_VERIFICADO', NULL, NULL, NULL),
    ('b0000000-0000-0000-0000-000000000004', 'MEDICAMENTO', 'Losartana 50 mg', '2026-05-12', 'DIA', '22222222-2222-2222-2222-222222222222', 'PROFISSIONAL_SAUDE', 'Dra. Ana Ribeiro', NULL, 'VERIFICADO', '22222222-2222-2222-2222-222222222222', NULL, 'b0000000-0000-0000-0000-000000000001'),
    ('b0000000-0000-0000-0000-000000000005', 'MEDICAMENTO', 'Losartana 50 mg', '2026-05-13', 'DIA', NULL, 'UNIDADE_SAUDE', 'Farmácia da UBS Vila Nova', NULL, 'VERIFICADO', NULL, 'a0000000-0000-0000-0000-000000000001', NULL),
    ('b0000000-0000-0000-0000-000000000006', 'MEDICAMENTO', 'Captopril 25 mg', '2026-05-12', 'DIA', '22222222-2222-2222-2222-222222222222', 'PROFISSIONAL_SAUDE', 'Dra. Ana Ribeiro', NULL, 'VERIFICADO', '22222222-2222-2222-2222-222222222222', NULL, 'b0000000-0000-0000-0000-000000000001'),
    ('b0000000-0000-0000-0000-000000000007', 'MEDICAMENTO', 'Vitamina D', '2026-02-01', 'MES', '11111111-1111-1111-1111-111111111111', 'PACIENTE', 'Informado pelo paciente', NULL, 'NAO_VERIFICADO', NULL, NULL, NULL),
    ('b0000000-0000-0000-0000-000000000008', 'VACINA', 'Influenza', '2026-04-20', 'DIA', NULL, 'SISTEMA_EXTERNO', 'Sistema de vacinação (simulado)', 'demo-vac-1', 'AGUARDANDO', NULL, NULL, NULL),
    ('b0000000-0000-0000-0000-000000000009', 'EXAME', 'Hemograma completo', '2026-05-20', 'DIA', NULL, 'SISTEMA_EXTERNO', 'Laboratório (simulado)', 'demo-exa-1', 'AGUARDANDO', NULL, NULL, NULL)
) AS v (id, category, title, event_date, prec, recorded_by, source, info, external_id, verification, verified_by, unit, encounter)
ON CONFLICT DO NOTHING;

INSERT INTO health_encounters (id, encounter_type, specialty, professional_name)
VALUES ('b0000000-0000-0000-0000-000000000001', 'CONSULTA', 'Medicina de família', 'Dra. Ana Ribeiro') ON CONFLICT DO NOTHING;
INSERT INTO health_conditions (id, kind, cid10, clinical_status)
VALUES ('b0000000-0000-0000-0000-000000000002', 'DIAGNOSTICO', 'I10', 'ATIVA') ON CONFLICT DO NOTHING;
INSERT INTO health_allergies (id, allergen_type, severity, reaction)
VALUES ('b0000000-0000-0000-0000-000000000003', 'MEDICAMENTO', 'MODERADA', 'Manchas na pele') ON CONFLICT DO NOTHING;
INSERT INTO health_medications (id, kind, dosage, frequency, route, start_date, use_status, prescriber_name, quantity_dispensed, prescription_id)
VALUES ('b0000000-0000-0000-0000-000000000004', 'PRESCRITO', '50 mg', '1 vez ao dia', 'Oral', '2026-05-12', 'EM_USO', 'Dra. Ana Ribeiro', NULL, NULL),
       ('b0000000-0000-0000-0000-000000000005', 'DISPENSADO', '50 mg', NULL, NULL, NULL, NULL, NULL, '30 comprimidos', 'b0000000-0000-0000-0000-000000000004'),
       ('b0000000-0000-0000-0000-000000000006', 'ADMINISTRADO', '25 mg', 'Dose única', 'Oral', NULL, NULL, NULL, NULL, NULL),
       ('b0000000-0000-0000-0000-000000000007', 'DECLARADO_PACIENTE', '1 cápsula', '1 vez por semana', 'Oral', '2026-02-01', 'EM_USO', NULL, NULL, NULL)
ON CONFLICT DO NOTHING;
INSERT INTO health_vaccinations (id, dose, lot) VALUES ('b0000000-0000-0000-0000-000000000008', 'Dose anual', 'DEMO-01') ON CONFLICT DO NOTHING;
INSERT INTO health_exams (id, status, laboratory, report)
VALUES ('b0000000-0000-0000-0000-000000000009', 'DISPONIVEL', 'Laboratório (simulado)', 'Laudo fictício de demonstração.') ON CONFLICT DO NOTHING;
INSERT INTO health_exam_parameters (exam_id, position, name, result_value, unit, reference_range)
VALUES ('b0000000-0000-0000-0000-000000000009', 0, 'Hemoglobina', '13,5', 'g/dL', '12,0 a 16,0') ON CONFLICT DO NOTHING;
