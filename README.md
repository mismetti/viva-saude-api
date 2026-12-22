# VIVA+ Saúde — API (backend)

Backend da plataforma VIVA+ Saúde, feito em **Java 25, Spring Boot 4.2 (Spring Framework 7, Spring Security 7, Hibernate 7), PostgreSQL 16 + PostGIS e Flyway**. Roda localmente. O único serviço externo é opcional: os dados oficiais da Rede SUS (CNES e IBGE), descritos em [Rede SUS com dados oficiais](#rede-sus-com-dados-oficiais).

## Como rodar

Pré-requisitos: **JDK 25** (ex.: Eclipse Temurin 25), **Maven 3.9+** e **Docker** (para o banco e para os testes de integração).

```bash
cp .env.example .env              # ajuste as senhas
docker compose up -d              # PostgreSQL 16 + PostGIS em localhost:5432

# o Spring não lê .env sozinho: exporte as variáveis
set -a; source .env; set +a       # Linux/macOS (no Windows, defina as variáveis no terminal ou na IDE)

mvn spring-boot:run               # perfil "local" por padrão (com dados de demonstração)
```

| O quê | Onde |
|---|---|
| Swagger UI | http://localhost:8080/swagger-ui.html |
| OpenAPI JSON | http://localhost:8080/v3/api-docs |
| Health check | http://localhost:8080/actuator/health |

**Usuários de demonstração** (perfil `local`, senha `Demo@12345`):

| E-mail | Perfil | Observação |
|---|---|---|
| marina.alves@exemplo.com | PACIENTE | Dra. Ana tem autorização de atendimento |
| joao.pereira@exemplo.com | PACIENTE | Sem autorização: Dra. Ana recebe 403 |
| ana.ribeiro@exemplo.gov.br | PROFISSIONAL_SAUDE | |
| carlos.mendes@exemplo.gov.br | PROFISSIONAL_SAUDE | Sem pacientes: serve para testar transferências |
| roberto.campos@exemplo.gov.br | GESTOR | Transfere pacientes entre profissionais e atualiza os dados de contato deles |
| camila.souza@exemplo.gov.br | ADMIN | |

```bash
# login: access token no corpo, refresh token no cookie HttpOnly (guardado em cookies.txt)
curl -s -c cookies.txt -X POST localhost:8080/api/v1/auth/login -H 'Content-Type: application/json' \
  -d '{"email":"marina.alves@exemplo.com","password":"Demo@12345"}'

# renovar (usa e troca o cookie)
curl -s -b cookies.txt -c cookies.txt -X POST localhost:8080/api/v1/auth/refresh

# recuperação de senha simulada: o "e-mail" fica na caixa de desenvolvimento
curl -s -X POST localhost:8080/api/v1/auth/password/forgot -H 'Content-Type: application/json' \
  -d '{"email":"marina.alves@exemplo.com"}'
curl -s 'localhost:8080/api/v1/dev/mailbox?email=marina.alves@exemplo.com'
```

> O `maven-enforcer-plugin` interrompe o build com uma mensagem clara se o JDK for anterior ao 25.

### Testes

```bash
mvn test
```

- **Testes de unidade** (JUnit 5 + Mockito) rodam sem banco.
- **Testes de integração** (`ApiIntegrationTest`, `AuthFlowIntegrationTest`, `AuthorizationIntegrationTest`, `HealthRecordIntegrationTest`, `OfficialDataIntegrationTest`) sobem a aplicação inteira contra um PostGIS em container (Testcontainers 2), compartilhando um único contêiner e contexto. Sem Docker disponível, são **pulados automaticamente**.
- Hoje são 164 testes. `OfficialDataIntegrationTest` usa clientes falsos do CNES e do IBGE, sem rede; os demais rodam com `app.official-data.enabled=false`. Os do prontuário cobrem acesso em todas as categorias, origem e verificação, tipos de medicamento, filtros, paginação e documentos (arquivo no armazenamento e não no banco, migração dos arquivos antigos, emulador do Cloud Storage). Os de autenticação e autorização cobrem: cadastro (perfil forçado a PACIENTE, duplicidade, validação de CPF/e-mail/senha), login e bloqueio por tentativas, rotação de refresh token e detecção de reuso, cookie de refresh recusado vindo de origem não autorizada, logout imediato (inclusive em todos os dispositivos), recuperação e troca de senha, tokens forjados ou sem sessão, acesso de paciente a outro paciente, profissional com e sem autorização, gestor e admin sem acesso a dados de paciente, endpoints de admin e indicadores, e ausência de senhas/tokens nas respostas e nos logs.

## Arquitetura

Monólito modular em camadas. Cada módulo de domínio é um pacote com as próprias camadas. O que é compartilhado fica em `shared`.

```
br.vivamais.saude
├── shared/                      infraestrutura comum
│   ├── api/                     ApiResponse, ApiError, PageResponse (envelope padrão)
│   ├── config/                  AppProperties (app.*), OpenAPI, Clock
│   ├── exception/               ApiException, exceções comuns, GlobalExceptionHandler
│   ├── persistence/             BaseEntity (UUID, created_at, updated_at)
│   └── security/                SecurityConfig, JWT (emissão/validação), handlers 401/403 em JSON
└── modules/
    ├── auth/          ✅ usuários, autenticação, sessões, perfis e administração de contas
    ├── network/       ✅ rede pública de saúde (busca + proximidade com PostGIS; dados oficiais do CNES e malhas do IBGE)
    ├── crisis/        ✅ ajuda em crises (público, sem banco)
    ├── privacy/       ✅ auditoria e privacidade (registro imutável + "quem acessou meus dados")
    ├── patient/       ✅ cadastro do paciente, regra de acesso e autorizações de atendimento
    ├── healthrecord/  ✅ prontuário longitudinal (10 categorias, linha do tempo, documentos)
    ├── medication/    ⏳ funções além do histórico (registros ficam em healthrecord)
    ├── vaccination/   ⏳ idem
    ├── exam/          ⏳ idem
    ├── appointment/   ⏳ agendamento de consultas, encaminhamentos e avaliação da consulta
    ├── mentalhealth/  ⏳ saúde mental (conteúdos)
    └── analytics/     🟡 indicadores de contas prontos (indicadores de saúde pendentes)
```

Dentro de cada módulo:

```
controller → service → repository → banco
    ↑ dto ↔ mapper ↔ entity
```

- **controller**: só HTTP (rota, validação de entrada, documentação). Nunca expõe entidade JPA.
- **service**: regras de negócio e transações.
- **repository**: Spring Data JPA. Consultas espaciais em SQL nativo.
- **entity / dto / mapper**: os mappers são classes simples e explícitas, sem MapStruct nem Lombok.

Os módulos ⏳ já existem como pacotes com `package-info.java`, que descreve o escopo de cada um.

### Padrões transversais

| Tema | Como foi resolvido |
|---|---|
| Respostas | Sempre `{ "success", "data" \| "error", "timestamp" }`. O erro traz `code` estável, `message` segura, `status`, `path` e `fields[]` |
| Exceções | `GlobalExceptionHandler`: 400 validação/parâmetros, 401, 403, 404, 405, 409, 415, 422 regra de negócio, 500 genérico (logado, sem vazar detalhes) |
| Segurança | Veja "Autenticação e controle de acesso" abaixo |
| Login | Mesma mensagem para e-mail inexistente, senha errada, conta inativa ou bloqueada. Comparação de hash mesmo sem usuário (tempo constante). Bloqueio temporário após tentativas erradas. Toda tentativa é auditada |
| Banco | Flyway é dono do esquema (`ddl-auto=validate`). Dados de demonstração ficam em `db/seed`, como migrações repetíveis, carregadas só no perfil `local` |
| PostGIS | `health_units.location` (`geography`) é mantida por gatilho a partir de latitude/longitude, com índice GiST e busca `ST_DWithin` + `ST_Distance` |
| Configuração | Tudo por variável de ambiente (`.env.example`). `AppProperties` é validado: sem `JWT_SECRET` (mínimo 32 bytes) a aplicação não sobe |
| Perfis | `local` (seeds + Swagger) e `prod` (Swagger desligado, segredos obrigatórios) |

### Spring Boot 4.2

| Mudança | No projeto |
|---|---|
| Starters modulares | `spring-boot-starter-webmvc`, `spring-boot-starter-security-oauth2-resource-server`, `spring-boot-starter-flyway`; testes com `spring-boot-starter-webmvc-test` e `spring-boot-starter-security-test` |
| Jackson 3 (`tools.jackson`) | O código injeta `JsonMapper`. As anotações continuam em `com.fasterxml.jackson.annotation` |
| Testcontainers 2 | `testcontainers-postgresql` / `testcontainers-junit-jupiter`, classe `org.testcontainers.postgresql.PostgreSQLContainer` |
| `TestRestTemplate` descontinuado | O teste de integração usa o `HttpClient` do próprio JDK |
| springdoc 3.x | Linha compatível com o Boot 4 |
| Coluna `jsonb` da auditoria | Gravada como texto JSON já serializado (`@ColumnTransformer(write = "?::jsonb")`), sem depender do mapeador JSON do Hibernate |

### Java 25 no código

| Recurso | Onde |
|---|---|
| Virtual threads (`spring.threads.virtual.enabled`) | Todas as requisições HTTP. Bom para uma API que passa a maior parte do tempo esperando o banco |
| Corpo de construtor flexível — validação antes de `super()` (JEP 513, Java 25) | `User` normaliza o e-mail e `HealthUnit` valida as coordenadas antes de construir a entidade base |
| Variáveis sem nome `_` (JEP 456, Java 22) | Parâmetros não usados nas `Specification` de `HealthUnitSpecs` |
| Pattern matching em `switch` | `GlobalExceptionHandler` |
| Records | Todos os DTOs, `ApiResponse`, `AppProperties` e projeções nos testes |

O Mockito roda como `-javaagent` explícito no surefire. No JDK 21+ o carregamento dinâmico de agentes gera aviso, e versões futuras vão bloqueá-lo.

### LGPD já aplicada na base

- **Auditoria imutável:** `audit_events` não aceita UPDATE nem DELETE (gatilho no banco + `@Immutable`). O evento grava em transação própria, então tentativas que falham também ficam registradas.
- **Minimização:** o IP é guardado só como HMAC com uma chave secreta (`AUDIT_IP_PEPPER`). Sem a chave, o IP não é gravado. O JWT carrega só id, perfil, nome e id da sessão.
- **Direito de acesso:** `GET /api/v1/privacy/me/access-log` mostra ao titular quem acessou os dados dele.
- **Estatísticas:** veja [Estatísticas de saúde](#estatísticas-de-saúde). Grupos com menos de `app.privacy.min-group-size` pessoas (padrão 10) ficam ocultos.

## Estatísticas de saúde

`GET /api/v1/indicators/health` devolve atendimentos e encaminhamentos do prontuário, só agregados e anonimizados (LGPD art. 12). Filtros: `months` (1 a 24), `municipality` e `category` (`SAUDE_MENTAL`, `ATENCAO_BASICA`, `ESPECIALIDADES`).

| Proteção | Como |
|---|---|
| Fonte já anonimizada | O módulo lê só as views `analytics_encounters` e `analytics_referrals` (V11). Elas não têm nome, CPF, CNS, contato, endereço, nome de profissional nem texto livre. Data vira mês, nascimento vira faixa etária na data do atendimento, unidade vira município, especialidade vira categoria |
| Só registros oficiais | Entram registros de profissional, unidade ou sistema externo. Fica de fora o que o paciente informou, o que foi excluído e o que só tem o ano |
| Pessoas, não registros | Um grupo só aparece com pelo menos `min-group-size` pessoas distintas. Um paciente com 15 consultas continua sendo uma pessoa |
| Supressão complementar | Se numa distribuição só um grupo for ocultado, o menor grupo visível também é, para que o oculto não seja descoberto subtraindo do total |
| Saída mínima | Só contagens. O id usado para contar pessoas nunca sai da API |
| Prestação de contas | Cada consulta grava `READ_HEALTH_INDICATORS` na auditoria, com o recorte usado e sem titular |

Com os poucos pacientes de demonstração, quase todos os números aparecem ocultos: é o comportamento esperado até o banco ter dados suficientes.

## Autenticação e controle de acesso

### Tokens e sessões

| Peça | Como funciona |
|---|---|
| Access token | JWT HS256, **15 min**, enviado no corpo do login/refresh. Claims: `sub` (id), `role`, `name`, `sid` (sessão), `jti`. Sem CPF, e-mail ou dado de saúde |
| Sessão | Cada login abre uma linha em `user_sessions` (limite absoluto de 30 dias). **Todo request confere se a sessão do token está ativa** — por isso logout, troca de senha, desativação de conta e mudança de perfil valem na hora, mesmo com JWT |
| Refresh token | 256 bits aleatórios, **uso único** (rotação a cada renovação), 7 dias. Vai só no cookie `vs_refresh`: `HttpOnly`, `SameSite=Strict`, `Path=/api/v1/auth`, `Secure` fora do perfil local. No banco só o SHA-256 |
| Reuso de refresh | Apresentar um refresh token já usado (sinal de roubo) revoga a sessão inteira e é auditado |
| Senhas | BCrypt custo 12 (hashes antigos com custo menor são atualizados no login). Política: 8 a 72 bytes, com letras e números |
| Bloqueio | 5 senhas erradas seguidas → conta bloqueada por 15 min (resposta continua genérica) |
| Recuperação | `POST /auth/password/forgot` responde sempre igual. Código de uso único, 30 min, só hash no banco. **Sem e-mail real nesta etapa**: no perfil local a mensagem aparece em `GET /api/v1/dev/mailbox?email=` (a aplicação se recusa a subir com a caixa simulada no perfil `prod`) |
| Logs e respostas | DTOs com senha/token mascaram `toString()`; entidade `User` nunca sai da API; CPF sempre mascarado (`***.982.247-**`); violações de integridade logam só o nome da restrição. Há teste que confere que nenhum token ou senha aparece no log |

**No frontend:** guarde o access token só em memória; chame a API com `credentials: 'include'` para o navegador enviar o cookie; ao receber 401, chame `POST /api/v1/auth/refresh` uma vez e repita a requisição. O CORS já permite credenciais para `CORS_ALLOWED_ORIGINS`.

### Perfis e permissões

As permissões são derivadas do perfil **no servidor** (`Role` → `Permission`); o token só carrega o perfil.

| Perfil | Permissões | Pode |
|---|---|---|
| PACIENTE | `PATIENT_DATA_SELF` | Ver e editar só os próprios dados; ver e revogar quem tem acesso a eles |
| PROFISSIONAL_SAUDE | `PATIENT_DATA_AUTHORIZED`, `HEALTH_INDICATORS_READ` | Ver dados de pacientes com **autorização de atendimento ativa** (`care_access_grants`); ver as estatísticas de saúde anonimizadas |
| GESTOR | `INDICATORS_READ`, `HEALTH_INDICATORS_READ`, `CARE_ACCESS_MANAGE`, `PATIENT_REGISTRATION_MANAGE` | Indicadores agregados (com supressão de grupos pequenos). Ver os pacientes ativos (só nome e idade) e quem os atende, e transferir o atendimento entre profissionais. Atualizar telefone, endereço, contato de emergência e unidade de referência do paciente (com motivo; a leitura e a alteração aparecem para o paciente). **Não** lê dados de saúde nem CPF, CNS ou e-mail |
| ADMIN | `USERS_MANAGE`, `SETTINGS_READ`, `INDICATORS_READ`, `HEALTH_INDICATORS_READ` | Contas, perfis, configurações e estatísticas agregadas. **Não** vê a lista de pacientes nem quem os atende, não concede nem transfere acesso e não lê dados de saúde individuais |

Autorização em três camadas: regra por URL no `SecurityConfig`, `@PreAuthorize` em cada endpoint, e `PatientAccessPolicy` nos serviços. **O id de paciente que vem do frontend nunca prova nada**: ele só diz qual paciente se quer ver; a política decide a partir do usuário do token e do banco. Negativas respondem 403 `PATIENT_ACCESS_DENIED` com a mesma mensagem exista ou não o paciente, e ficam na auditoria. Todo módulo futuro de dados de saúde deve chamar `PatientAccessPolicy.requireAccess(usuarioDoToken, patientId, ação)`.

### Migrations deste módulo

| Migration | O quê |
|---|---|
| `V5__users_profile_and_roles.sql` | Perfis em português (converte os antigos), CPF único, telefone, nascimento, aceite de termos, último login, contador e bloqueio de login |
| `V6__sessions_and_tokens.sql` | `user_sessions`, `refresh_tokens`, `password_reset_tokens` (só hashes) |
| `V7__care_access_grants.sql` | Autorizações de atendimento profissional → paciente |
| `db/seed/R__demo_users.sql` | Usuários de demonstração dos 4 perfis + autorização Dra. Ana → Marina |
| `V11__analytics_views.sql` | Views anonimizadas para as estatísticas de saúde |
| `V12__cnes_and_ibge.sql` | Origem da unidade (CNES ou demonstração), código do município, localização aproximada; malhas de estados e municípios do IBGE; controle de sincronização do CNES |

## Prontuário longitudinal

Todo registro tem o mesmo formato: `record` (título, data do evento e `provenance`) + `details` (campos da categoria).

| Regra | Como funciona |
|---|---|
| Origem | `PACIENTE`, `PROFISSIONAL_SAUDE`, `UNIDADE_SAUDE` ou `SISTEMA_EXTERNO`. Definida a partir do token e **imutável** (gatilho no banco). Paciente só cria `PACIENTE`; `SISTEMA_EXTERNO` não é aceito pela API |
| Datas | `eventDate` (quando aconteceu, com precisão DIA/MES/ANO) é separada de `recordedAt` (quando foi registrado) |
| Verificação | `NAO_VERIFICADO`, `AGUARDANDO`, `VERIFICADO`. Só profissional autorizado muda, e a origem continua a mesma |
| Medicamentos | `PRESCRITO`, `DISPENSADO`, `ADMINISTRADO` e `DECLARADO_PACIENTE` são registros distintos. Registro do paciente é sempre declarado (API e gatilho). Dispensado e administrado não têm "em uso" |
| Vacinas | Só o que foi registrado, com `notice` avisando que ausência de registro não é ausência de vacinação |
| Textos e arquivos | Listas e linha do tempo não trazem laudo, resumo, observação completa nem arquivo. O arquivo fica fora do banco (bucket do Cloud Storage em produção, pasta `data/documents` em desenvolvimento) e só sai em `/documents/{id}/content` |
| Correção | Só quem fez o registro, com motivo e a `version` consultada (409 `RECORD_CHANGED` se mudou depois). A versão anterior vai para `health_record_revisions` (somente inserção), a origem não muda e a verificação volta ao estado inicial. O tipo do medicamento e o arquivo de um documento não são corrigíveis: exclua e registre de novo |
| Exclusão | Lógica e com motivo, só por quem fez o registro. Sai de todas as consultas; o paciente ainda vê em `deleted-health-records` quem excluiu, quando e por quê |
| Auditoria | Toda escrita e toda leitura por profissional aparecem em "Quem acessou meus dados" |

Filtros de todas as listas: `from`, `to`, `source`, `verification`, `healthUnitId`, `encounterId`, `q`, `page`, `size` (máx. 100). A linha do tempo aceita `category` repetido; as categorias têm filtros próprios (ex.: `kind` e `useStatus` em medicamentos).

| Migration | O quê |
|---|---|
| `V8__patient_profiles.sql` | CNS, endereço, contato de emergência e unidade de referência |
| `V9__health_records.sql` | Tabela comum, uma tabela por categoria, gatilhos de procedência |
| `V10__health_record_revisions.sql` | Versão do registro, exclusão lógica e histórico de alterações |
| `db/seed/R__demo_users_health_records.sql` | Prontuário fictício da Marina (só perfil local) |

Limite atual: ainda não há importador de sistemas externos.

## Endpoints atuais

Documentação completa e testável no Swagger (`/swagger-ui.html`, botão **Authorize** com o access token).

| Método | Rota | Acesso |
|---|---|---|
| POST | `/api/v1/auth/register` | público (cria sempre PACIENTE) |
| POST | `/api/v1/auth/login` | público |
| POST | `/api/v1/auth/refresh` | público, cookie `vs_refresh` |
| POST | `/api/v1/auth/logout` | access token ou cookie |
| POST | `/api/v1/auth/logout-all` | autenticado |
| POST | `/api/v1/auth/password/forgot` · `/api/v1/auth/password/reset` | público |
| GET | `/api/v1/auth/me` | autenticado |
| GET · PUT | `/api/v1/users/me` | autenticado (próprio perfil) |
| POST | `/api/v1/users/me/password` | autenticado |
| GET | `/api/v1/patients/me/summary` | PACIENTE |
| GET | `/api/v1/patients/{patientId}/summary` | PACIENTE (só ele) · PROFISSIONAL_SAUDE (só autorizados) |
| GET | `/api/v1/patients/{id ou me}/profile` | PACIENTE (só ele) · PROFISSIONAL_SAUDE (só autorizados) |
| PUT | `/api/v1/patients/me/profile` | PACIENTE |
| GET | `/api/v1/patients/{id ou me}/health-records` | histórico completo: PACIENTE (só ele) · PROFISSIONAL_SAUDE (só autorizados) |
| PATCH | `/api/v1/patients/{id}/health-records/{recordId}/verification` | PROFISSIONAL_SAUDE autorizado |
| GET · POST | `/api/v1/patients/{id ou me}/{categoria}` | idem histórico. Categorias: `conditions`, `allergies`, `medications`, `vaccinations`, `exams`, `encounters`, `procedures`, `referrals`, `clinical-notes` (POST só profissional), `documents` (POST multipart) |
| GET | `/api/v1/patients/{id ou me}/{categoria}/{recordId}` | idem histórico |
| PUT | `/api/v1/patients/{id ou me}/{categoria}/{recordId}` | quem fez o registro (correção) |
| POST | `/api/v1/patients/{id ou me}/health-records/{recordId}/deletion` | quem fez o registro (exclusão lógica) |
| GET | `/api/v1/patients/{id ou me}/health-records/{recordId}/revisions` | idem histórico; de registro excluído, só o paciente |
| GET | `/api/v1/patients/me/deleted-health-records` | PACIENTE |
| GET | `/api/v1/patients/{id ou me}/documents/{recordId}/content` | idem histórico (download) |
| GET | `/api/v1/patients` | PROFISSIONAL_SAUDE (seus pacientes autorizados) |
| GET | `/api/v1/care-access/me` | PACIENTE · PROFISSIONAL_SAUDE |
| POST | `/api/v1/care-access` | GESTOR |
| DELETE | `/api/v1/care-access/{grantId}` | GESTOR · PACIENTE dono da autorização |
| GET | `/api/v1/care-access/patients?search=&page=&size=` | GESTOR (pacientes ativos, nome e idade, e quem os atende) |
| GET · PUT | `/api/v1/care-access/patients/{id}/registration` | GESTOR (dados de contato e unidade de referência do paciente; PUT exige motivo e `expectedUpdatedAt`) |
| GET | `/api/v1/care-access/professionals` | GESTOR (profissionais ativos e quantos pacientes atendem) |
| POST | `/api/v1/care-access/transfers` | GESTOR (encerra a autorização do profissional de origem, se houver, e abre uma para o de destino, numa só transação) |
| GET | `/api/v1/indicators/users` | GESTOR · ADMIN |
| GET | `/api/v1/indicators/health?months=&municipality=&category=` | PROFISSIONAL_SAUDE · GESTOR · ADMIN (só agregados anonimizados) |
| GET · POST | `/api/v1/admin/users` | ADMIN |
| GET | `/api/v1/admin/users/{id}` | ADMIN |
| PATCH | `/api/v1/admin/users/{id}/role` · `/api/v1/admin/users/{id}/status` | ADMIN (não na própria conta) |
| GET | `/api/v1/admin/settings` | ADMIN |
| GET | `/api/v1/dev/mailbox?email=` | só perfil local (caixa de e-mail simulada) |
| GET | `/api/v1/privacy/me/access-log` | autenticado |
| GET | `/api/v1/health-units?name=&municipality=&municipalityCode=&type=&page=&size=` | público |
| GET | `/api/v1/health-units/nearby?lat=&lng=&radiusKm=&type=&limit=` | público |
| GET | `/api/v1/health-units/states` · `/api/v1/health-units/states/{uf}/municipalities` | público |
| GET | `/api/v1/health-units/{id}` | público |
| GET | `/api/v1/crisis/contacts` · `/api/v1/crisis/guidance` | público |

## Rede SUS com dados oficiais

As unidades vêm do **CNES** (Cadastro Nacional de Estabelecimentos de Saúde), pela [API de Dados Abertos do Ministério da Saúde](https://apidadosabertos.saude.gov.br), e os limites de estados e municípios vêm das **malhas do IBGE**. Tudo é baixado sob demanda e guardado no PostGIS:

1. `GET /health-units/nearby` descobre o estado do ponto pela malha do IBGE (baixada na primeira vez), acha os municípios que o raio alcança e sincroniza os que estão sem dados ou com mais de `refresh-after` (padrão 7 dias). A busca em si é feita no banco com `ST_DWithin`.
2. `GET /health-units?municipalityCode=` (código IBGE de 7 dígitos) sincroniza aquele município e lista as unidades.
3. A sincronização busca UBS (tipos 1 e 2), CAPS (70), UPA e pronto-socorro (73, 20) e hospitais (5, 7, 15, 21, 62) ativos, em paralelo, e fica só com os que atendem pelo SUS ou são públicos. CAPS AD e CAPS IJ são reconhecidos pelo nome.
4. Se o CNES estiver fora do ar, a API devolve o que já tem; sem nada guardado, responde 503 `OFFICIAL_DATA_UNAVAILABLE`.

**Localização aproximada:** muitas unidades do CNES têm uma coordenada genérica da cidade ou ficam fora do município. A API marca `locationApproximate=true` quando 6 ou mais unidades de bairros diferentes estão a menos de 400 m umas das outras, ou quando o ponto fica a mais de 2 km do limite do município. Essas unidades não entram na busca por proximidade; aparecem na lista do município, com o endereço.

**LGPD:** a localização da pessoa só é usada na consulta ao banco: não é gravada nem registrada em log. Ao Ministério da Saúde e ao IBGE vão apenas códigos de município e de estado. E-mail e CNPJ do estabelecimento, que o CNES devolve, não são guardados.

| Variável | Padrão | O quê |
|---|---|---|
| `OFFICIAL_DATA_ENABLED` | `true` | `false` volta às unidades de demonstração, sem chamadas externas |

Com os dados oficiais ligados, as unidades de demonstração do seed ficam fora das buscas. Outras opções em `app.official-data` no `application.yml` (URLs, prazo de atualização, tempo limite, chamadas simultâneas).

## Próximos passos sugeridos

1. **healthrecord**: importação de sistemas externos.
2. **appointment**: ao agendar, criar a autorização de atendimento automaticamente (com validade) em vez de depender da gestão.
3. Envio real de e-mail: implementar `PasswordMailSender` com o provedor escolhido.
4. Limite de requisições por IP no login e no "esqueci minha senha" (hoje o bloqueio é por conta).
5. Configurações editáveis pelo ADMIN (hoje `/admin/settings` é só leitura).
6. Integração do frontend: trocar o login simulado por `/auth/login` + `/auth/refresh`, e os perfis `paciente/profissional/gestor` por `PACIENTE/PROFISSIONAL_SAUDE/GESTOR/ADMIN`.

## Produção com Docker

O `docker-compose.prod.yml` sobe três serviços: PostgreSQL/PostGIS, a API (perfil `prod`) e o front (nginx). O nginx repassa `/api` para a API, então o navegador acessa tudo numa origem só.

```bash
cp .env.prod.example .env.prod      # preencha PUBLIC_URL e os segredos (openssl rand -base64 48)
docker compose -f docker-compose.prod.yml --env-file .env.prod up -d --build
```

- Só o front publica porta (`HTTP_PORT`, padrão 80). O banco fica numa rede interna, sem acesso de fora.
- Coloque HTTPS na frente, com um proxy ou balanceador que tenha TLS, porque o cookie de refresh exige HTTPS.
- O perfil `prod` não carrega os dados de demonstração e desliga o Swagger.
- Os arquivos dos documentos clínicos ficam no volume `documents` (`DOCUMENTS_STORAGE=local`), porque fora do Google Cloud não há bucket. Inclua esse volume no backup, junto com o banco.
- O front é construído direto do GitHub. Para usar uma pasta local, defina `FRONT_CONTEXT` no `.env.prod`.
- Cada repositório tem seu próprio `Dockerfile`, e as imagens podem ser construídas separadamente.

## Produção no Fly.io (API) + HostGator (front)

O `fly.toml` define a região `gru` (São Paulo, perto do Neon), uma máquina sempre ligada e a verificação de saúde em `/actuator/health`. Como o front fica em outro domínio, o cookie de login usa `SameSite=None`. Mesmo assim, outro site não consegue usar esse cookie, porque o CORS recusa qualquer origem fora de `CORS_ALLOWED_ORIGINS`; há teste para isso.

Os segredos ficam só no Fly:

```bash
fly secrets set \
  DB_URL="jdbc:postgresql://<host-direto-do-neon>/vivasaude?sslmode=require" \
  DB_USERNAME="neondb_owner" DB_PASSWORD="<senha>" \
  JWT_SECRET="$(openssl rand -base64 48)" AUDIT_IP_PEPPER="$(openssl rand -base64 48)" \
  CORS_ALLOWED_ORIGINS="https://<site-na-hostgator>"
fly deploy
```

- O `DB_URL` começa com `jdbc:` e não leva usuário nem senha.
- Use o host **sem** `-pooler`, porque o Flyway trava a tabela de histórico durante a migração.
- Prefira um domínio próprio para a API (`fly certs add api.seudominio.com.br`), no mesmo domínio do site. Assim dá para voltar a `REFRESH_COOKIE_SAME_SITE=Strict`, e o login também se mantém em navegadores que bloqueiam cookies entre domínios, como o Safari.

## Produção no Google Cloud Run

O script `deploy/cloudrun/deploy.sh` faz o deploy completo:
- constrói a imagem pelo `Dockerfile`, no Cloud Build;
- cria os segredos no Secret Manager, só na primeira vez;
- publica o serviço em `southamerica-east1` (São Paulo, perto do Neon).

O jeito mais simples de rodar é pelo **Cloud Shell**, no console do GCP, porque lá não é preciso instalar nada:

```bash
git clone https://github.com/mismetti/viva-saude-api.git && cd viva-saude-api
PROJECT_ID=<id-do-projeto> CORS_ALLOWED_ORIGINS=https://<site> bash deploy/cloudrun/deploy.sh
```

- **Primeira execução.** O script pergunta `DB_URL`, `DB_USERNAME` e `DB_PASSWORD` e guarda os três no Secret Manager. O `JWT_SECRET` e o `AUDIT_IP_PEPPER` são gerados automaticamente. Nada fica em arquivo nem no histórico do terminal.
- **Próximas execuções.** O script reaproveita os segredos e só publica a versão nova. Para trocar um segredo: `gcloud secrets versions add vs-db-password --data-file=-`.
- **Configuração do serviço.** 1 vCPU e 1 GiB de memória. O *startup CPU boost* acelera a subida do Java. Por padrão o serviço tem de 0 a 3 instâncias; com `MIN_INSTANCES=1`, a primeira requisição não espera a API subir, mas isso tem custo.
- **Porta.** A API usa a porta informada em `PORT` pelo Cloud Run; sem ela, usa 8080.
- **Cookie de login.** O site fica em outro domínio, então o cookie usa `SameSite=None`. O CORS só aceita o endereço passado em `CORS_ALLOWED_ORIGINS`.
- **Documentos clínicos.** Os arquivos (PDF, JPEG, PNG) ficam no bucket privado `gs://<projeto>-documentos`, criado pelo script em São Paulo, sem acesso público. O banco guarda só os metadados e o SHA-256, conferido a cada download. A conta do Cloud Run só pode criar e ler arquivos: não apaga nem sobrescreve. Arquivos que ainda estiverem no banco (versões até dez/2026) são copiados para o bucket na subida e só então apagados da tabela antiga.
- **Front.** Depois do deploy, coloque a URL do serviço (`https://viva-saude-api-....run.app`) em `VITE_API_URL`, no `.env.hostgator` do front, e rode `npm run build:hostgator`.

### Deploy automático pelo GitHub

Cada push na `main` dispara o workflow `.github/workflows/deploy-cloudrun.yml`:
1. roda todos os testes (`mvn verify`); se algum falhar, nada é publicado;
2. constrói a imagem pelo `Dockerfile` e envia para o Artifact Registry com a tag do commit;
3. publica a nova revisão no Cloud Run e confere se `/actuator/health` responde `UP`.

Também dá para publicar na mão em **Actions → Deploy no Cloud Run → Run workflow**. Para voltar a uma versão anterior, use **Cloud Run → viva-saude-api → Revisões** e mande o tráfego para a revisão antiga; cada revisão tem o rótulo `commit` com o hash do git.

O GitHub entra no Google sem chave nem senha guardada (*Workload Identity Federation*). Só jobs da branch `main` deste repositório são aceitos, e a conta `github-deployer` só pode enviar imagens e publicar revisões. A configuração do lado do Google é feita uma vez:

```bash
PROJECT_ID=vivasaude-back GITHUB_REPO=mismetti/viva-saude-api bash deploy/cloudrun/setup-github-deploy.sh
```

O workflow troca só a imagem: variáveis, segredos e CORS continuam os do serviço. Para mudá-los, rode o `deploy.sh`.
