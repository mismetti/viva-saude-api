-- Dados de demonstração (somente perfil "local"). Senha de todos: Demo@12345
-- CPFs fictícios, porém com dígitos verificadores válidos.
-- Migração repetível e idempotente: pode rodar de novo sem duplicar nem sobrescrever senhas.
INSERT INTO users (id, email, password_hash, full_name, role, cpf, phone, birth_date, terms_accepted_at)
VALUES ('11111111-1111-1111-1111-111111111111', 'marina.alves@exemplo.com',
        '$2a$10$sS9jKh0zi1B6YqFI9Q1CTei/mmjh9ptM8LOrcq4fptlVk7sjUBVJO', 'Marina Alves', 'PACIENTE',
        '52998224725', '81988887777', '1991-03-14', now()),
       ('44444444-4444-4444-4444-444444444444', 'joao.pereira@exemplo.com',
        '$2a$10$sS9jKh0zi1B6YqFI9Q1CTei/mmjh9ptM8LOrcq4fptlVk7sjUBVJO', 'João Pereira', 'PACIENTE',
        '12345678909', '81977776666', '1985-11-02', now()),
       ('22222222-2222-2222-2222-222222222222', 'ana.ribeiro@exemplo.gov.br',
        '$2a$10$sS9jKh0zi1B6YqFI9Q1CTei/mmjh9ptM8LOrcq4fptlVk7sjUBVJO', 'Dra. Ana Ribeiro', 'PROFISSIONAL_SAUDE',
        '98765432100', NULL, NULL, now()),
       ('33333333-3333-3333-3333-333333333333', 'roberto.campos@exemplo.gov.br',
        '$2a$10$sS9jKh0zi1B6YqFI9Q1CTei/mmjh9ptM8LOrcq4fptlVk7sjUBVJO', 'Roberto Campos', 'GESTOR',
        '11144477735', NULL, NULL, now()),
       ('55555555-5555-5555-5555-555555555555', 'camila.souza@exemplo.gov.br',
        '$2a$10$sS9jKh0zi1B6YqFI9Q1CTei/mmjh9ptM8LOrcq4fptlVk7sjUBVJO', 'Camila Souza', 'ADMIN',
        '39053344705', NULL, NULL, now()),
       ('77777777-7777-7777-7777-777777777777', 'carlos.mendes@exemplo.gov.br',
        '$2a$10$sS9jKh0zi1B6YqFI9Q1CTei/mmjh9ptM8LOrcq4fptlVk7sjUBVJO', 'Dr. Carlos Mendes', 'PROFISSIONAL_SAUDE',
        '28541736008', NULL, NULL, now())
ON CONFLICT (id) DO UPDATE SET role = EXCLUDED.role, cpf = EXCLUDED.cpf;

-- Dra. Ana está autorizada a atender Marina (mas não João).
INSERT INTO care_access_grants (id, patient_id, professional_id, reason, granted_by)
VALUES ('66666666-6666-6666-6666-666666666666', '11111111-1111-1111-1111-111111111111',
        '22222222-2222-2222-2222-222222222222', 'Acompanhamento na UBS Vila Nova',
        '55555555-5555-5555-5555-555555555555')
ON CONFLICT DO NOTHING;
