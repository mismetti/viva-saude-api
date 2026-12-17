-- Unidades FICTÍCIAS para demonstração (perfil "local"). Telefones e endereços não são reais.
INSERT INTO health_units (id, name, unit_type, municipality, state, address, phone, opening_hours, latitude, longitude)
VALUES ('a0000000-0000-0000-0000-000000000001', 'UBS Vila Nova', 'UBS', 'Recife', 'PE', 'Rua das Acácias, 120', '(81) 0000-0101', 'Seg a sex, 7h às 19h', -8.0476, -34.8770),
       ('a0000000-0000-0000-0000-000000000002', 'CAPS II Jardim Esperança', 'CAPS', 'Recife', 'PE', 'Av. Esperança, 455', '(81) 0000-0202', 'Seg a sex, 8h às 18h', -8.0560, -34.8950),
       ('a0000000-0000-0000-0000-000000000003', 'CAPS AD Travessia', 'CAPS_AD', 'Recife', 'PE', 'Rua do Sol, 78', '(81) 0000-0303', 'Seg a sex, 8h às 18h', -8.0640, -34.8720),
       ('a0000000-0000-0000-0000-000000000004', 'CAPS IJ Ciranda', 'CAPS_IJ', 'Olinda', 'PE', 'Rua dos Coqueiros, 30', '(81) 0000-0404', 'Seg a sex, 8h às 17h', -8.0090, -34.8550),
       ('a0000000-0000-0000-0000-000000000005', 'UPA 24h Centro', 'UPA', 'Recife', 'PE', 'Av. Principal, 1000', '(81) 0000-0505', 'Aberta 24 horas', -8.0700, -34.9000),
       ('a0000000-0000-0000-0000-000000000006', 'Hospital Municipal São Lucas', 'HOSPITAL', 'Jaboatão dos Guararapes', 'PE', 'Rodovia Litorânea, 2200', '(81) 0000-0606', 'Aberto 24 horas', -8.1800, -34.9300),
       ('a0000000-0000-0000-0000-000000000007', 'UBS Boa Vista', 'UBS', 'Olinda', 'PE', 'Praça da Matriz, 15', '(81) 0000-0707', 'Seg a sex, 7h às 17h', -8.0130, -34.8450)
ON CONFLICT (id) DO NOTHING;

INSERT INTO health_unit_services (health_unit_id, service)
VALUES ('a0000000-0000-0000-0000-000000000001', 'Consultas'),
       ('a0000000-0000-0000-0000-000000000001', 'Vacinação'),
       ('a0000000-0000-0000-0000-000000000001', 'Saúde mental na atenção básica'),
       ('a0000000-0000-0000-0000-000000000002', 'Acolhimento sem agendamento'),
       ('a0000000-0000-0000-0000-000000000002', 'Psicoterapia em grupo'),
       ('a0000000-0000-0000-0000-000000000002', 'Psiquiatria'),
       ('a0000000-0000-0000-0000-000000000003', 'Cuidado em álcool e outras drogas'),
       ('a0000000-0000-0000-0000-000000000003', 'Redução de danos'),
       ('a0000000-0000-0000-0000-000000000004', 'Saúde mental de crianças e adolescentes'),
       ('a0000000-0000-0000-0000-000000000004', 'Apoio às famílias'),
       ('a0000000-0000-0000-0000-000000000005', 'Urgência e emergência'),
       ('a0000000-0000-0000-0000-000000000006', 'Emergência'),
       ('a0000000-0000-0000-0000-000000000006', 'Internação'),
       ('a0000000-0000-0000-0000-000000000006', 'Leitos de saúde mental'),
       ('a0000000-0000-0000-0000-000000000007', 'Consultas'),
       ('a0000000-0000-0000-0000-000000000007', 'Odontologia')
ON CONFLICT DO NOTHING;
