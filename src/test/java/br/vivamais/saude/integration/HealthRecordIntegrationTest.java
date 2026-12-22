package br.vivamais.saude.integration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import br.vivamais.saude.modules.healthrecord.storage.DocumentStorage;
import br.vivamais.saude.modules.healthrecord.storage.LegacyDocumentMigration;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.dao.DataAccessException;
import tools.jackson.databind.JsonNode;

import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Cadastro do paciente e prontuário longitudinal: acesso, procedência, filtros e documentos. */
class HealthRecordIntegrationTest extends IntegrationTestSupport {

    static final String UBS_VILA_NOVA = "a0000000-0000-0000-0000-000000000001";
    static final String[] CATEGORIES = {"health-records", "conditions", "allergies", "medications", "vaccinations", "exams",
            "encounters", "procedures", "referrals", "documents", "clinical-notes"};

    /** Paciente novo a cada teste, com a Dra. Ana autorizada. */
    String patientId;
    String patient;
    String ana;

    @BeforeEach
    void newPatient() throws Exception {
        Session s = login(registerPatient(), "Senha@2026");
        patientId = s.user().path("id").asString();
        patient = s.accessToken();
        ana = login(ANA, DEMO_PASSWORD).accessToken();
        Res grant = post("/api/v1/care-access", Map.of("patientId", patientId, "professionalId", ANA_ID, "reason", "Teste"),
                login(ROBERTO, DEMO_PASSWORD).accessToken(), null);
        assertThat(grant.status()).as(grant.raw()).isEqualTo(201);
    }

    // ---- apoio -------------------------------------------------------------------------------

    static Map<String, Object> body(String title, String date, Map<String, ?> recordExtra, Map<String, ?> details) {
        Map<String, Object> record = new LinkedHashMap<>(Map.of("title", title, "eventDate", date));
        record.putAll(recordExtra);
        return Map.of("record", record, "details", details);
    }

    String path(String category) {
        return "/api/v1/patients/" + patientId + "/" + category;
    }

    Res create(String category, String token, Map<String, Object> body) throws Exception {
        return post(path(category), body, token, null);
    }

    String created(String category, String token, Map<String, Object> body) throws Exception {
        Res r = create(category, token, body);
        assertThat(r.status()).as(r.raw()).isEqualTo(201);
        return r.data().path("record").path("id").asString();
    }

    static List<String> titles(Res r) {
        assertThat(r.status()).as(r.raw()).isEqualTo(200);
        List<String> titles = new ArrayList<>();
        r.data().path("items").forEach(i -> titles.add(i.path("record").path("title").asString()));
        return titles;
    }

    HttpResponse<byte[]> raw(HttpRequest.Builder b, String token) throws Exception {
        return HTTP.send(b.header("Authorization", "Bearer " + token).build(), HttpResponse.BodyHandlers.ofByteArray());
    }

    HttpResponse<byte[]> upload(String token, String metadata, String fileName, byte[] content) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(("--B\r\nContent-Disposition: form-data; name=\"metadata\"\r\nContent-Type: application/json\r\n\r\n" + metadata
                + "\r\n--B\r\nContent-Disposition: form-data; name=\"file\"; filename=\"" + fileName
                + "\"\r\nContent-Type: application/pdf\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        out.write(content);
        out.write("\r\n--B--\r\n".getBytes(StandardCharsets.UTF_8));
        return raw(HttpRequest.newBuilder(URI.create("http://localhost:" + port + path("documents")))
                .header("Content-Type", "multipart/form-data; boundary=B")
                .POST(HttpRequest.BodyPublishers.ofByteArray(out.toByteArray())), token);
    }

    // ---- cadastro ----------------------------------------------------------------------------

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void patientMaintainsOwnProfile(CapturedOutput log) throws Exception {
        assertThat(get("/api/v1/patients/me/profile", patient).data().path("fullName").asString()).isEqualTo("Paciente de Teste");

        String cns = cnsFor(patientId);
        Map<String, Object> request = new LinkedHashMap<>(Map.of(
                "fullName", "Paciente Atualizado", "birthDate", "1990-05-20", "cns", cns, "phone", "(81) 98888-1234",
                "address", Map.of("street", "Rua A", "city", "Recife", "state", "pe", "zipCode", "50000-000"),
                "emergencyContact", Map.of("name", "Contato", "relationship", "Mãe", "phone", "81977770000"),
                "referenceUnitId", UBS_VILA_NOVA));
        Res updated = put("/api/v1/patients/me/profile", request, patient);
        assertThat(updated.status()).as(updated.raw()).isEqualTo(200);

        JsonNode p = get("/api/v1/patients/me/profile", patient).data();
        assertThat(p.path("fullName").asString()).isEqualTo("Paciente Atualizado");
        assertThat(p.path("cns").asString()).isEqualTo(cns);
        assertThat(p.path("cpf").asString()).startsWith("***.");
        assertThat(p.path("email").asString()).endsWith("@exemplo.com");
        assertThat(p.path("address").path("state").asString()).isEqualTo("PE");
        assertThat(p.path("address").path("zipCode").asString()).isEqualTo("50000000");
        assertThat(p.path("emergencyContact").path("phone").asString()).isEqualTo("81977770000");
        assertThat(p.path("referenceUnit").path("name").asString()).isEqualTo("UBS Vila Nova");

        // Profissional autorizado lê, com CNS mascarado, e não altera.
        Res forAna = get(path("profile"), ana);
        assertThat(forAna.status()).isEqualTo(200);
        assertThat(forAna.raw()).doesNotContain(cns);
        assertThat(put("/api/v1/patients/me/profile", request, ana).status()).isEqualTo(403);

        // CPF já gravado não muda; CNS inválido é recusado; CNS de outra pessoa conflita.
        request.put("cpf", "52998224725");
        assertThat(put("/api/v1/patients/me/profile", request, patient).errorCode()).isEqualTo("CPF_CHANGE_NOT_ALLOWED");
        request.remove("cpf");
        request.put("cns", "700000000000001");
        assertThat(put("/api/v1/patients/me/profile", request, patient).status()).isEqualTo(400);
        request.put("cns", "700000000000005");
        assertThat(put("/api/v1/patients/me/profile", request, patient).status()).as("CNS da Marina").isEqualTo(409);
        assertThat(log.getAll()).contains("ux_patient_profiles_cns").doesNotContain("700000000000005");
    }

    @Test
    void cpfCanBeAddedOnceWhenAccountHasNone() throws Exception {
        jdbc.update("UPDATE users SET cpf = NULL WHERE id = ?::uuid", patientId);
        Map<String, Object> request = new LinkedHashMap<>(Map.of("fullName", "Sem CPF", "birthDate", "1990-05-20"));
        assertThat(put("/api/v1/patients/me/profile", request, patient).status()).isEqualTo(200);
        assertThat(get("/api/v1/patients/me/profile", patient).data().has("cpf")).isFalse();
        request.put("cpf", randomCpf());
        Res r = put("/api/v1/patients/me/profile", request, patient);
        assertThat(r.status()).as(r.raw()).isEqualTo(200);
        assertThat(r.data().path("cpf").asString()).startsWith("***.");
    }

    /** CNS válido derivado do id, para não repetir entre testes. */
    static String cnsFor(String id) {
        long seed = Math.floorMod(UUID.fromString(id).getMostSignificantBits(), 10_000_000_000_000L);
        for (int last = 0; ; last++) {
            for (int d = 0; d < 10; d++) {
                String cns = "7" + String.format("%013d", (seed + last) % 10_000_000_000_000L) + d;
                int sum = 0;
                for (int i = 0; i < 15; i++) {
                    sum += (cns.charAt(i) - '0') * (15 - i);
                }
                if (sum % 11 == 0) {
                    return cns;
                }
            }
        }
    }

    // ---- acesso ------------------------------------------------------------------------------

    @Test
    void onlyOwnerAndAuthorizedProfessionalsReachEveryEndpoint() throws Exception {
        String joao = login(JOAO, DEMO_PASSWORD).accessToken();
        String roberto = login(ROBERTO, DEMO_PASSWORD).accessToken();
        String camila = login(CAMILA, DEMO_PASSWORD).accessToken();
        for (String c : CATEGORIES) {
            assertThat(get(path(c), patient).status()).as(c).isEqualTo(200);
            assertThat(get("/api/v1/patients/me/" + c, patient).status()).as(c).isEqualTo(200);
            assertThat(get(path(c), ana).status()).as(c).isEqualTo(200);
            Res other = get(path(c), joao);
            assertThat(other.status()).as(c).isEqualTo(403);
            assertThat(other.errorCode()).isEqualTo("PATIENT_ACCESS_DENIED");
            assertThat(get(path(c), roberto).status()).as(c).isEqualTo(403);
            assertThat(get(path(c), camila).status()).as(c).isEqualTo(403);
            assertThat(get(path(c), null).status()).as(c).isEqualTo(401);
            // A Dra. Ana não tem autorização para o João, nem um prontuário "me".
            assertThat(get("/api/v1/patients/" + JOAO_ID + "/" + c, ana).status()).as(c).isEqualTo(403);
            assertThat(get("/api/v1/patients/me/" + c, ana).status()).as(c).isEqualTo(403);
        }
        assertThat(get("/api/v1/patients/xyz/allergies", patient).status()).isEqualTo(400);
    }

    @Test
    void writesAndSingleReadsAreProtectedToo() throws Exception {
        Map<String, Object> allergy = body("Látex", "2020-01-01", Map.of(), Map.of("allergenType", "OUTRO"));
        String id = created("allergies", patient, allergy);
        String joao = login(JOAO, DEMO_PASSWORD).accessToken();

        assertThat(create("allergies", joao, allergy).status()).isEqualTo(403);
        assertThat(get(path("allergies/" + id), joao).status()).isEqualTo(403);
        // Pedir o registro alheio "dentro" do próprio prontuário não funciona.
        assertThat(get("/api/v1/patients/me/allergies/" + id, joao).status()).isEqualTo(404);
        // Nem buscar em outra categoria.
        assertThat(get(path("conditions/" + id), patient).status()).isEqualTo(404);

        // Revogou, perdeu o acesso na hora.
        assertThat(get(path("allergies/" + id), ana).status()).isEqualTo(200);
        String grantId = get("/api/v1/care-access/me", patient).data().get(0).path("id").asString();
        assertThat(delete("/api/v1/care-access/" + grantId, patient).status()).isEqualTo(200);
        assertThat(get(path("allergies/" + id), ana).status()).isEqualTo(403);
        assertThat(create("allergies", ana, allergy).status()).isEqualTo(403);

        assertThat(get("/api/v1/privacy/me/access-log", patient).data().toString())
                .contains("Dra. Ana Ribeiro", "READ_HEALTH_RECORD", "HEALTH_RECORD_CREATED");
    }

    // ---- rastreabilidade ---------------------------------------------------------------------

    @Test
    void patientRecordIsAlwaysSelfReportedAndUnverified() throws Exception {
        Res r = create("conditions", patient, body("Enxaqueca", "2015-08-17", Map.of("eventDatePrecision", "ANO"),
                Map.of("kind", "CONDICAO", "clinicalStatus", "ATIVA")));
        assertThat(r.status()).as(r.raw()).isEqualTo(201);
        JsonNode record = r.data().path("record");
        JsonNode p = record.path("provenance");
        assertThat(p.path("source").asString()).isEqualTo("PACIENTE");
        assertThat(p.path("verificationStatus").asString()).isEqualTo("NAO_VERIFICADO");
        assertThat(p.path("recordedBy").asString()).isEqualTo("Paciente de Teste");
        assertThat(p.path("recordedAt").asString()).startsWith(String.valueOf(java.time.Instant.now().atOffset(java.time.ZoneOffset.UTC).getYear()));
        assertThat(p.path("informationSource").asString()).isNotBlank();
        assertThat(record.path("eventDate").asString()).as("só o ano é conhecido").isEqualTo("2015-01-01");
        assertThat(record.path("eventDatePrecision").asString()).isEqualTo("ANO");

        for (String source : List.of("PROFISSIONAL_SAUDE", "UNIDADE_SAUDE", "SISTEMA_EXTERNO")) {
            assertThat(create("conditions", patient, body("X", "2020-01-01", Map.of("source", source, "healthUnitId", UBS_VILA_NOVA),
                    Map.of("kind", "CONDICAO", "clinicalStatus", "ATIVA"))).errorCode()).as(source).isEqualTo("SOURCE_NOT_ALLOWED");
        }
        assertThat(create("conditions", patient, body("X", "2020-01-01", Map.of(),
                Map.of("kind", "DIAGNOSTICO", "clinicalStatus", "ATIVA"))).errorCode()).isEqualTo("DIAGNOSIS_NOT_ALLOWED");
        assertThat(create("clinical-notes", patient, body("X", "2020-01-01", Map.of(), Map.of("content", "texto"))).errorCode())
                .isEqualTo("SOURCE_NOT_ALLOWED");
    }

    @Test
    void professionalRecordsCarryTheirOwnSource() throws Exception {
        Map<String, Object> details = Map.of("kind", "DIAGNOSTICO", "clinicalStatus", "ATIVA", "cid10", "E11");
        JsonNode own = create("conditions", ana, body("Diabetes tipo 2", "2026-01-10", Map.of(), details))
                .data().path("record").path("provenance");
        assertThat(own.path("source").asString()).isEqualTo("PROFISSIONAL_SAUDE");
        assertThat(own.path("recordedBy").asString()).isEqualTo("Dra. Ana Ribeiro");
        assertThat(own.path("verificationStatus").asString()).isEqualTo("VERIFICADO");

        assertThat(create("conditions", ana, body("X", "2026-01-10", Map.of("source", "UNIDADE_SAUDE"), details)).errorCode())
                .isEqualTo("HEALTH_UNIT_REQUIRED");
        JsonNode unit = create("conditions", ana, body("X", "2026-01-10",
                Map.of("source", "UNIDADE_SAUDE", "healthUnitId", UBS_VILA_NOVA), details)).data().path("record");
        assertThat(unit.path("provenance").path("informationSource").asString()).isEqualTo("UBS Vila Nova");
        assertThat(unit.path("healthUnitName").asString()).isEqualTo("UBS Vila Nova");

        // Relato do paciente anotado na consulta continua sendo do paciente, sem verificação.
        JsonNode told = create("allergies", ana, body("Camarão", "2018-01-01", Map.of("source", "PACIENTE"),
                Map.of("allergenType", "ALIMENTO"))).data().path("record").path("provenance");
        assertThat(told.path("source").asString()).isEqualTo("PACIENTE");
        assertThat(told.path("recordedBy").asString()).isEqualTo("Dra. Ana Ribeiro");
        assertThat(told.path("verificationStatus").asString()).isEqualTo("NAO_VERIFICADO");

        assertThat(create("conditions", ana, body("X", "2026-01-10", Map.of("source", "SISTEMA_EXTERNO"), details)).errorCode())
                .isEqualTo("SOURCE_NOT_ALLOWED");
    }

    @Test
    void verificationChangesStatusButNeverTheSource() throws Exception {
        String id = created("vaccinations", patient, body("Febre amarela", "2019-03-01", Map.of(), Map.of("dose", "Dose única")));
        String verification = path("health-records/" + id + "/verification");

        assertThat(patch(verification, Map.of("status", "VERIFICADO"), patient).status()).isEqualTo(403);
        Res r = patch(verification, Map.of("status", "VERIFICADO"), ana);
        assertThat(r.status()).as(r.raw()).isEqualTo(200);

        JsonNode p = get(path("vaccinations/" + id), patient).data().path("record").path("provenance");
        assertThat(p.path("source").asString()).isEqualTo("PACIENTE");
        assertThat(p.path("verificationStatus").asString()).isEqualTo("VERIFICADO");
        assertThat(p.path("verifiedBy").asString()).isEqualTo("Dra. Ana Ribeiro");

        assertThat(patch(verification, Map.of("status", "AGUARDANDO"), ana).data().path("provenance").has("verifiedBy")).isFalse();

        // Nem direto no banco a origem muda.
        assertThatThrownBy(() -> jdbc.update("UPDATE health_records SET source = 'PROFISSIONAL_SAUDE' WHERE id = ?::uuid", id))
                .isInstanceOf(DataAccessException.class).hasMessageContaining("imutável");
    }

    @Test
    void invalidCommonDataIsRejected() throws Exception {
        Map<String, Object> details = Map.of("allergenType", "OUTRO");
        assertThat(create("allergies", patient, body("X", LocalDate.now().plusDays(3).toString(), Map.of(), details)).errorCode())
                .isEqualTo("EVENT_DATE_IN_FUTURE");
        assertThat(create("allergies", patient, body("X", "2020-01-01", Map.of("healthUnitId", UUID.randomUUID()), details)).errorCode())
                .isEqualTo("INVALID_HEALTH_UNIT");
        // Atendimento de outro paciente (Marina) não pode ser ligado.
        assertThat(create("allergies", patient, body("X", "2020-01-01",
                Map.of("encounterId", "b0000000-0000-0000-0000-000000000001"), details)).errorCode()).isEqualTo("INVALID_ENCOUNTER");
        Res invalid = create("allergies", patient, body(" ", "2020-01-01", Map.of(), Map.of()));
        assertThat(invalid.status()).isEqualTo(400);
        assertThat(invalid.raw()).contains("record.title", "details.allergenType");
    }

    // ---- medicamentos e vacinas --------------------------------------------------------------

    @Test
    void medicationKindsAreNeverMixed() throws Exception {
        String declared = created("medications", patient, body("Vitamina C", "2026-01-01", Map.of(), Map.of("useStatus", "EM_USO")));
        assertThat(get(path("medications/" + declared), patient).data().path("details").path("kind").asString())
                .isEqualTo("DECLARADO_PACIENTE");
        for (String kind : List.of("PRESCRITO", "DISPENSADO", "ADMINISTRADO")) {
            assertThat(create("medications", patient, body("X", "2026-01-01", Map.of(), Map.of("kind", kind))).errorCode())
                    .as(kind).isEqualTo("MEDICATION_KIND_NOT_ALLOWED");
        }
        assertThat(create("medications", ana, body("X", "2026-01-01", Map.of(), Map.of("kind", "DECLARADO_PACIENTE"))).errorCode())
                .isEqualTo("MEDICATION_KIND_NOT_ALLOWED");

        String prescribed = created("medications", ana, body("Metformina 850 mg", "2026-01-10", Map.of(),
                Map.of("kind", "PRESCRITO", "dosage", "850 mg", "useStatus", "EM_USO")));
        created("medications", ana, body("Metformina 850 mg", "2026-01-11", Map.of("source", "UNIDADE_SAUDE", "healthUnitId", UBS_VILA_NOVA),
                Map.of("kind", "DISPENSADO", "quantityDispensed", "60 comprimidos", "prescriptionId", prescribed)));
        created("medications", ana, body("Dipirona", "2026-01-10", Map.of(), Map.of("kind", "ADMINISTRADO", "dosage", "1 g")));

        // Dispensar não é usar; e só prescrição do mesmo paciente pode ser ligada.
        assertThat(create("medications", ana, body("X", "2026-01-11", Map.of(),
                Map.of("kind", "DISPENSADO", "useStatus", "EM_USO"))).errorCode()).isEqualTo("INVALID_MEDICATION");
        assertThat(create("medications", ana, body("X", "2026-01-11", Map.of(),
                Map.of("kind", "DISPENSADO", "prescriptionId", "b0000000-0000-0000-0000-000000000004"))).errorCode())
                .isEqualTo("INVALID_PRESCRIPTION");
        assertThat(create("medications", ana, body("X", "2026-01-11", Map.of(),
                Map.of("kind", "DISPENSADO", "prescriptionId", declared))).errorCode()).isEqualTo("INVALID_PRESCRIPTION");

        for (String kind : List.of("PRESCRITO", "DISPENSADO", "ADMINISTRADO", "DECLARADO_PACIENTE")) {
            JsonNode items = get(path("medications?kind=" + kind), patient).data().path("items");
            assertThat(items.size()).as(kind).isEqualTo(1);
            assertThat(items.get(0).path("details").path("kind").asString()).isEqualTo(kind);
        }
        assertThat(titles(get(path("medications?useStatus=EM_USO"), patient))).containsExactly("Metformina 850 mg", "Vitamina C");

        // O tipo também aparece no histórico completo.
        List<String> kinds = new ArrayList<>();
        get(path("health-records"), patient).data().path("items").forEach(i -> kinds.add(i.path("medicationKind").asString()));
        assertThat(kinds).containsExactlyInAnyOrder("PRESCRITO", "DISPENSADO", "ADMINISTRADO", "DECLARADO_PACIENTE");

        // O banco recusa a troca mesmo sem passar pela API.
        assertThatThrownBy(() -> jdbc.update("UPDATE health_medications SET kind = 'PRESCRITO' WHERE id = ?::uuid", declared))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void endedMedicationIsHistoryNotCurrentUse() throws Exception {
        Map<String, Object> ended = Map.of("startDate", "2020-01-01", "endDate", "2020-02-01");
        String id = created("medications", patient, body("Amoxicilina", "2020-01-01", Map.of(), ended));
        assertThat(get(path("medications/" + id), patient).data().path("details").path("useStatus").asString()).isEqualTo("FINALIZADO");
        assertThat(create("medications", patient, body("X", "2020-01-01", Map.of(),
                Map.of("endDate", "2020-02-01", "useStatus", "EM_USO"))).errorCode()).isEqualTo("INVALID_MEDICATION");
        assertThat(create("medications", patient, body("X", "2020-01-01", Map.of(),
                Map.of("startDate", "2020-02-01", "endDate", "2020-01-01"))).errorCode()).isEqualTo("INVALID_MEDICATION");
    }

    @Test
    void missingVaccineRecordIsNotPresentedAsNotVaccinated() throws Exception {
        Res empty = get(path("vaccinations"), patient);
        assertThat(empty.data().path("totalElements").asInt()).isZero();
        assertThat(empty.data().path("notice").asString()).contains("não significa que ela não foi tomada");
        assertThat(get(path("health-records"), patient).data().path("notice").asString()).contains("não significa");
    }

    // ---- histórico completo, filtros e paginação ---------------------------------------------

    @Test
    void timelineIsPagedFilteredAndLight() throws Exception {
        String encounter = created("encounters", ana, body("Consulta inicial", "2026-02-01", Map.of(),
                Map.of("type", "CONSULTA", "specialty", "Clínica geral", "summary", "RESUMO-SIGILOSO")));
        created("exams", ana, body("Glicemia 100%", "2026-02-03", Map.of("encounterId", encounter), Map.of("status", "DISPONIVEL",
                "report", "LAUDO-COMPLETO", "parameters", List.of(Map.of("name", "Glicose", "value", "99", "unit", "mg/dL")))));
        created("procedures", ana, body("Curativo", "2026-02-04", Map.of(), Map.of("sigtapCode", "0301100284")));
        created("referrals", ana, body("Endocrinologia", "2026-02-05", Map.of(),
                Map.of("specialty", "Endocrinologia", "priority", "ROTINA", "status", "SOLICITADO")));
        created("clinical-notes", ana, body("Evolução", "2026-02-06", Map.of("notes", "NOTA-INTERNA"), Map.of("content", "a".repeat(400))));
        created("allergies", patient, body("Pólen", "2012-01-01", Map.of(), Map.of("allergenType", "AMBIENTAL")));

        Res all = get(path("health-records"), patient);
        assertThat(titles(all)).containsExactly("Evolução", "Endocrinologia", "Curativo", "Glicemia 100%", "Consulta inicial", "Pólen");
        assertThat(all.raw()).doesNotContain("LAUDO-COMPLETO", "RESUMO-SIGILOSO", "NOTA-INTERNA", "aaaa");

        Res page = get(path("health-records?page=1&size=4"), patient);
        assertThat(titles(page)).containsExactly("Consulta inicial", "Pólen");
        assertThat(page.data().path("totalElements").asInt()).isEqualTo(6);
        assertThat(page.data().path("totalPages").asInt()).isEqualTo(2);

        assertThat(titles(get(path("health-records?category=EXAME&category=ALERGIA"), patient))).containsExactly("Glicemia 100%", "Pólen");
        assertThat(titles(get(path("health-records?source=PACIENTE"), patient))).containsExactly("Pólen");
        assertThat(titles(get(path("health-records?verification=NAO_VERIFICADO"), patient))).containsExactly("Pólen");
        assertThat(titles(get(path("health-records?from=2026-02-03&to=2026-02-04"), patient))).containsExactly("Curativo", "Glicemia 100%");
        assertThat(titles(get(path("health-records?encounterId=" + encounter), patient))).containsExactly("Glicemia 100%");
        assertThat(titles(get(path("health-records?q=glicemia"), patient))).containsExactly("Glicemia 100%");
        assertThat(titles(get(path("health-records?q=%25"), patient))).as("% não é curinga").containsExactly("Glicemia 100%");

        assertThat(get(path("health-records?from=2026-03-01&to=2026-02-01"), patient).errorCode()).isEqualTo("INVALID_PERIOD");
        assertThat(get(path("health-records?size=101"), patient).status()).isEqualTo(400);
        Res badDate = get(path("health-records?from=ontem"), patient);
        assertThat(badDate.status()).isEqualTo(400);
        assertThat(badDate.raw()).contains("Valor em formato inválido.").doesNotContain("java.");
        assertThat(get(path("health-records?category=XYZ"), patient).status()).isEqualTo(400);

        // Listas por categoria: sem textos longos. Consulta individual: completa.
        Res exams = get(path("exams?status=DISPONIVEL"), patient);
        assertThat(titles(exams)).hasSize(1);
        assertThat(exams.raw()).doesNotContain("LAUDO-COMPLETO", "Glicose");
        String examId = exams.data().path("items").get(0).path("record").path("id").asString();
        assertThat(get(path("exams/" + examId), patient).raw()).contains("LAUDO-COMPLETO", "Glicose");
        assertThat(get(path("encounters"), patient).raw()).doesNotContain("RESUMO-SIGILOSO");
        assertThat(get(path("encounters/" + encounter), patient).raw()).contains("RESUMO-SIGILOSO");
        JsonNode note = get(path("clinical-notes"), patient).data().path("items").get(0);
        assertThat(note.has("notes")).isFalse();
        assertThat(note.path("details").has("content")).isFalse();
        assertThat(note.path("details").path("excerpt").asString()).hasSize(161);
        String noteId = note.path("record").path("id").asString();
        assertThat(get(path("clinical-notes/" + noteId), patient).data().path("details").path("content").asString()).hasSize(400);
    }

    @Test
    void demoPatientHasAllFourSources() throws Exception {
        String marina = login(MARINA, DEMO_PASSWORD).accessToken();
        for (String source : List.of("PACIENTE", "PROFISSIONAL_SAUDE", "SISTEMA_EXTERNO", "UNIDADE_SAUDE")) {
            Res r = get("/api/v1/patients/me/health-records?source=" + source, marina);
            assertThat(titles(r)).as(source).isNotEmpty();
            r.data().path("items").forEach(i -> assertThat(i.path("record").path("provenance").path("source").asString()).isEqualTo(source));
        }
        JsonNode vaccine = get("/api/v1/patients/me/vaccinations", marina).data().path("items").get(0).path("record").path("provenance");
        assertThat(vaccine.path("externalId").asString()).isEqualTo("demo-vac-1");
        assertThat(vaccine.has("recordedBy")).as("importado não tem responsável").isFalse();
    }

    // ---- correção e exclusão -----------------------------------------------------------------

    static Map<String, Object> correction(long version, String title, String date, Map<String, ?> recordExtra, Map<String, ?> details) {
        Map<String, Object> m = new LinkedHashMap<>(body(title, date, recordExtra, details));
        m.put("version", version);
        m.put("reason", "Digitado errado");
        return m;
    }

    Res remove(String id, long version, String token) throws Exception {
        return post(path("health-records/" + id + "/deletion"), Map.of("version", version, "reason", "Registro duplicado"), token, null);
    }

    @Test
    void correctionKeepsPreviousVersionAndProvenance() throws Exception {
        Map<String, Object> penicillin = Map.of("allergenType", "MEDICAMENTO", "severity", "GRAVE");
        String id = created("allergies", patient, body("Penicilna", "2019-01-01", Map.of("informationSource", "Memória"), penicillin));
        assertThat(patch(path("health-records/" + id + "/verification"), Map.of("status", "VERIFICADO"), ana).status()).isEqualTo(200);

        // A versão mudou com a verificação: corrigir a partir da antiga conflita.
        Map<String, Object> details = Map.of("allergenType", "MEDICAMENTO", "severity", "LEVE");
        assertThat(put(path("allergies/" + id), correction(0, "Penicilina", "2019-02-01", Map.of(), details), patient).errorCode())
                .isEqualTo("RECORD_CHANGED");

        // Tentar trocar a origem junto com a correção não tem efeito.
        Res r = put(path("allergies/" + id), correction(1, "Penicilina", "2019-02-01",
                Map.of("source", "PROFISSIONAL_SAUDE", "informationSource", "Hospital"), details), patient);
        assertThat(r.status()).as(r.raw()).isEqualTo(200);
        JsonNode record = get(path("allergies/" + id), patient).data().path("record");
        assertThat(record.path("title").asString()).isEqualTo("Penicilina");
        assertThat(record.path("version").asInt()).isEqualTo(2);
        assertThat(record.path("correctedAt").asString()).isNotBlank();
        JsonNode p = record.path("provenance");
        assertThat(p.path("source").asString()).isEqualTo("PACIENTE");
        assertThat(p.path("informationSource").asString()).isEqualTo("Memória");
        assertThat(p.path("verificationStatus").asString()).as("conferência valia para o conteúdo antigo").isEqualTo("NAO_VERIFICADO");

        for (String token : List.of(patient, ana)) {
            JsonNode items = get(path("health-records/" + id + "/revisions"), token).data().path("items");
            assertThat(items.size()).isEqualTo(2);
            JsonNode last = items.get(0);
            assertThat(last.path("change").asString()).isEqualTo("CORRECAO");
            assertThat(last.path("reason").asString()).isEqualTo("Digitado errado");
            assertThat(last.path("changedBy").asString()).isEqualTo("Paciente de Teste");
            assertThat(last.path("previous").path("record").path("title").asString()).isEqualTo("Penicilna");
            assertThat(last.path("previous").path("details").path("severity").asString()).isEqualTo("GRAVE");
            assertThat(items.get(1).path("change").asString()).isEqualTo("VERIFICACAO");
        }
        assertThat(get(path("health-records/" + id + "/revisions"), login(JOAO, DEMO_PASSWORD).accessToken()).status()).isEqualTo(403);
        assertThat(get("/api/v1/privacy/me/access-log", patient).data().toString()).contains("HEALTH_RECORD_CORRECTED");

        assertThatThrownBy(() -> jdbc.update("UPDATE health_record_revisions SET reason = 'x' WHERE record_id = ?::uuid", id))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void onlyTheAuthorCorrectsOrDeletes() throws Exception {
        Map<String, Object> details = Map.of("allergenType", "OUTRO");
        String byPatient = created("allergies", patient, body("Pó", "2019-01-01", Map.of(), details));
        String byAna = created("allergies", ana, body("Iodo", "2019-01-01", Map.of(), details));
        Map<String, Object> change = correction(0, "Outro", "2019-01-01", Map.of(), details);

        assertThat(put(path("allergies/" + byAna), change, patient).errorCode()).isEqualTo("RECORD_NOT_OWNED");
        assertThat(put(path("allergies/" + byPatient), change, ana).errorCode()).isEqualTo("RECORD_NOT_OWNED");
        assertThat(remove(byAna, 0, patient).errorCode()).isEqualTo("RECORD_NOT_OWNED");
        assertThat(remove(byPatient, 0, ana).errorCode()).isEqualTo("RECORD_NOT_OWNED");
        String joao = login(JOAO, DEMO_PASSWORD).accessToken();
        assertThat(put(path("allergies/" + byPatient), change, joao).errorCode()).isEqualTo("PATIENT_ACCESS_DENIED");
        assertThat(remove(byPatient, 0, joao).errorCode()).isEqualTo("PATIENT_ACCESS_DENIED");

        Res own = put(path("allergies/" + byAna), change, ana);
        assertThat(own.status()).as(own.raw()).isEqualTo(200);
        assertThat(own.data().path("record").path("provenance").path("verificationStatus").asString()).isEqualTo("VERIFICADO");

        // Sem autorização ativa, nem a autora altera.
        String grantId = get("/api/v1/care-access/me", patient).data().get(0).path("id").asString();
        delete("/api/v1/care-access/" + grantId, patient);
        assertThat(remove(byAna, 1, ana).errorCode()).isEqualTo("PATIENT_ACCESS_DENIED");

        // Registro importado não tem autor: ninguém altera, nem o paciente.
        assertThat(post("/api/v1/patients/me/health-records/b0000000-0000-0000-0000-000000000008/deletion",
                Map.of("version", 0, "reason", "x"), login(MARINA, DEMO_PASSWORD).accessToken(), null).errorCode()).isEqualTo("RECORD_NOT_OWNED");
    }

    @Test
    void everyCategoryCanBeCorrected() throws Exception {
        Map<String, Map<String, Object>> details = new LinkedHashMap<>();
        details.put("conditions", Map.of("kind", "DIAGNOSTICO", "clinicalStatus", "RESOLVIDA", "resolvedOn", "2026-01-05"));
        details.put("allergies", Map.of("allergenType", "ALIMENTO", "reaction", "Coceira"));
        details.put("medications", Map.of("kind", "PRESCRITO", "dosage", "10 mg", "useStatus", "INTERROMPIDO"));
        details.put("vaccinations", Map.of("dose", "1ª dose", "lot", "L1"));
        details.put("exams", Map.of("status", "DISPONIVEL", "report", "Novo laudo", "parameters",
                List.of(Map.of("name", "B", "value", "2"), Map.of("name", "C", "value", "3"))));
        details.put("encounters", Map.of("type", "URGENCIA", "summary", "Novo resumo"));
        details.put("procedures", Map.of("outcome", "Sem intercorrências"));
        details.put("referrals", Map.of("specialty", "Cardiologia", "priority", "URGENTE", "status", "AGENDADO"));
        details.put("clinical-notes", Map.of("content", "Texto novo"));
        Map<String, Map<String, Object>> before = Map.of(
                "conditions", Map.of("kind", "CONDICAO", "clinicalStatus", "ATIVA"),
                "medications", Map.of("kind", "PRESCRITO", "useStatus", "EM_USO"),
                "exams", Map.of("status", "SOLICITADO", "parameters", List.of(Map.of("name", "A", "value", "1"))),
                "encounters", Map.of("type", "CONSULTA"),
                "referrals", Map.of("specialty", "X", "priority", "ROTINA", "status", "SOLICITADO"),
                "clinical-notes", Map.of("content", "Texto"), "allergies", Map.of("allergenType", "OUTRO"));
        for (var e : details.entrySet()) {
            String c = e.getKey();
            String id = created(c, ana, body("Antes", "2026-01-01", Map.of(), before.getOrDefault(c, Map.of())));
            Res r = put(path(c + "/" + id), correction(0, "Depois", "2026-01-02", Map.of("notes", "Obs"), e.getValue()), ana);
            assertThat(r.status()).as(c + " " + r.raw()).isEqualTo(200);
            JsonNode now = get(path(c + "/" + id), patient).data();
            assertThat(now.path("record").path("title").asString()).as(c).isEqualTo("Depois");
            assertThat(now.path("record").path("eventDate").asString()).as(c).isEqualTo("2026-01-02");
            assertThat(now.path("notes").asString()).as(c).isEqualTo("Obs");
            JsonNode expected = json.valueToTree(e.getValue());
            expected.propertyNames().forEach(f -> assertThat(now.path("details").path(f)).as(c + "." + f).isEqualTo(expected.path(f)));
        }
    }

    @Test
    void medicationKindCannotBeCorrected() throws Exception {
        String id = created("medications", ana, body("Losartana", "2026-01-01", Map.of(), Map.of("kind", "PRESCRITO")));
        assertThat(put(path("medications/" + id), correction(0, "Losartana", "2026-01-01", Map.of(), Map.of("kind", "DISPENSADO")), ana)
                .errorCode()).isEqualTo("MEDICATION_KIND_NOT_ALLOWED");
        assertThat(get(path("health-records/" + id + "/revisions"), ana).data().path("totalElements").asInt())
                .as("tentativa recusada não vira histórico").isZero();
    }

    @Test
    void deletionHidesTheRecordButKeepsTheTrail() throws Exception {
        String encounter = created("encounters", ana, body("Consulta errada", "2026-01-01", Map.of(), Map.of("type", "CONSULTA")));
        assertThat(post(path("health-records/" + encounter + "/deletion"), Map.of("version", 0), ana, null).status())
                .as("motivo é obrigatório").isEqualTo(400);
        assertThat(remove(encounter, 7, ana).errorCode()).isEqualTo("RECORD_CHANGED");
        Res r = remove(encounter, 0, ana);
        assertThat(r.status()).as(r.raw()).isEqualTo(200);

        for (String token : List.of(patient, ana)) {
            assertThat(titles(get(path("health-records"), token))).isEmpty();
            assertThat(titles(get(path("encounters"), token))).isEmpty();
            assertThat(get(path("encounters/" + encounter), token).status()).isEqualTo(404);
        }
        assertThat(remove(encounter, 1, ana).status()).isEqualTo(404);
        assertThat(patch(path("health-records/" + encounter + "/verification"), Map.of("status", "AGUARDANDO"), ana).status()).isEqualTo(404);
        assertThat(create("allergies", ana, body("X", "2026-01-01", Map.of("encounterId", encounter), Map.of("allergenType", "OUTRO")))
                .errorCode()).as("não dá para ligar a um atendimento excluído").isEqualTo("INVALID_ENCOUNTER");

        // O paciente continua vendo o que foi excluído, por quem e por quê; o profissional não.
        JsonNode gone = get("/api/v1/patients/me/deleted-health-records", patient).data().path("items").get(0);
        assertThat(gone.path("record").path("title").asString()).isEqualTo("Consulta errada");
        assertThat(gone.path("deletedBy").asString()).isEqualTo("Dra. Ana Ribeiro");
        assertThat(gone.path("reason").asString()).isEqualTo("Registro duplicado");
        assertThat(get(path("health-records/" + encounter + "/revisions"), patient).data().path("items").get(0).path("change").asString())
                .isEqualTo("EXCLUSAO");
        assertThat(get(path("health-records/" + encounter + "/revisions"), ana).status()).isEqualTo(404);
        assertThat(get("/api/v1/patients/me/deleted-health-records", ana).status()).isEqualTo(403);

        assertThat(jdbc.queryForObject("SELECT count(*) FROM health_encounters WHERE id = ?::uuid", Integer.class, encounter))
                .as("nada é apagado").isEqualTo(1);
        assertThatThrownBy(() -> jdbc.update("UPDATE health_records SET deleted_at = NULL, deleted_by = NULL, deletion_reason = NULL WHERE id = ?::uuid",
                encounter)).isInstanceOf(DataAccessException.class);
    }

    @Test
    void documentCorrectionNeverTouchesTheFile() throws Exception {
        byte[] pdf = "%PDF-1.4 ORIGINAL".getBytes(StandardCharsets.UTF_8);
        HttpResponse<byte[]> up = upload(patient, json.writeValueAsString(body("Laudo", "2026-03-01", Map.of(), Map.of("type", "LAUDO"))), "a.pdf", pdf);
        String id = json.readTree(new String(up.body(), StandardCharsets.UTF_8)).path("data").path("record").path("id").asString();
        Res r = put(path("documents/" + id), correction(0, "Receita", "2026-03-02", Map.of(), Map.of("type", "RECEITA")), patient);
        assertThat(r.status()).as(r.raw()).isEqualTo(200);
        assertThat(r.data().path("details").path("type").asString()).isEqualTo("RECEITA");
        assertThat(r.data().path("details").path("fileName").asString()).isEqualTo("a.pdf");
        URI content = URI.create("http://localhost:" + port + path("documents/" + id + "/content"));
        assertThat(raw(HttpRequest.newBuilder(content), patient).body()).isEqualTo(pdf);
        assertThat(remove(id, 1, patient).status()).isEqualTo(200);
        assertThat(raw(HttpRequest.newBuilder(content), patient).statusCode()).isEqualTo(404);
    }

    // ---- documentos --------------------------------------------------------------------------

    @Test
    void documentContentOnlyLeavesThroughDownload() throws Exception {
        String metadata = json.writeValueAsString(body("Laudo do coração", "2026-03-01", Map.of(), Map.of("type", "LAUDO")));
        byte[] pdf = "%PDF-1.4 CONTEUDO-DO-ARQUIVO".getBytes(StandardCharsets.UTF_8);

        HttpResponse<byte[]> created = upload(patient, metadata, "../../laudo.pdf", pdf);
        String raw = new String(created.body(), StandardCharsets.UTF_8);
        assertThat(created.statusCode()).as(raw).isEqualTo(201);
        JsonNode details = json.readTree(raw).path("data").path("details");
        assertThat(details.path("fileName").asString()).isEqualTo("laudo.pdf");
        assertThat(details.path("sizeBytes").asInt()).isEqualTo(pdf.length);
        assertThat(details.path("sha256").asString()).hasSize(64);
        String id = json.readTree(raw).path("data").path("record").path("id").asString();

        for (String p : List.of("documents?type=LAUDO", "documents/" + id, "health-records")) {
            Res r = get(path(p), patient);
            assertThat(r.raw()).as(p).contains("Laudo do coração").doesNotContain("CONTEUDO-DO-ARQUIVO");
        }

        HttpRequest.Builder download = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path("documents/" + id + "/content")));
        HttpResponse<byte[]> file = raw(download.copy(), ana);
        assertThat(file.statusCode()).isEqualTo(200);
        assertThat(file.body()).isEqualTo(pdf);
        assertThat(file.headers().firstValue("Content-Type")).hasValue("application/pdf");
        assertThat(file.headers().firstValue("Content-Disposition").orElse("")).startsWith("attachment");
        assertThat(raw(download.copy(), login(JOAO, DEMO_PASSWORD).accessToken()).statusCode()).isEqualTo(403);
        assertThat(get("/api/v1/privacy/me/access-log", patient).data().toString()).contains("READ_HEALTH_DOCUMENT");
    }

    @Autowired DocumentStorage storage;
    @Autowired LegacyDocumentMigration legacyMigration;

    @Test
    void documentFileGoesToStorageNotToTheDatabase() throws Exception {
        byte[] pdf = "%PDF-1.4 NO-ARMAZENAMENTO".getBytes(StandardCharsets.UTF_8);
        HttpResponse<byte[]> up = upload(patient, json.writeValueAsString(body("Exame", "2026-03-01", Map.of(), Map.of("type", "EXAME"))), "e.pdf", pdf);
        assertThat(up.statusCode()).isEqualTo(201);
        UUID id = UUID.fromString(json.readTree(new String(up.body(), StandardCharsets.UTF_8)).path("data").path("record").path("id").asString());

        assertThat(storage.get(DocumentStorage.keyOf(UUID.fromString(patientId), id))).hasValueSatisfying(c -> assertThat(c).isEqualTo(pdf));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM health_document_contents WHERE document_id = ?", Long.class, id)).isZero();
    }

    @Test
    void filesStillInTheDatabaseAreMovedToStorage() throws Exception {
        byte[] original = "%PDF-1.4 ANTIGO-NO-BANCO".getBytes(StandardCharsets.UTF_8);
        HttpResponse<byte[]> up = upload(patient, json.writeValueAsString(body("Laudo antigo", "2026-03-01", Map.of(), Map.of("type", "LAUDO"))), "antigo.pdf", original);
        UUID id = UUID.fromString(json.readTree(new String(up.body(), StandardCharsets.UTF_8)).path("data").path("record").path("id").asString());
        // Simula um documento da versão anterior: metadados de outro registro, arquivo só no banco.
        UUID legacyId = UUID.randomUUID();
        jdbc.execute("""
                CREATE TEMP TABLE r AS SELECT * FROM health_records WHERE id = '%1$s';
                CREATE TEMP TABLE d AS SELECT * FROM health_documents WHERE id = '%1$s';
                UPDATE r SET id = '%2$s'; UPDATE d SET id = '%2$s';
                INSERT INTO health_records SELECT * FROM r; INSERT INTO health_documents SELECT * FROM d;
                DROP TABLE r; DROP TABLE d;""".formatted(id, legacyId));
        jdbc.update("INSERT INTO health_document_contents (document_id, content) VALUES (?, ?)", legacyId, original);
        String key = DocumentStorage.keyOf(UUID.fromString(patientId), legacyId);
        assertThat(storage.get(key)).isEmpty();

        legacyMigration.migrate();
        legacyMigration.migrate(); // repetir não muda nada

        assertThat(storage.get(key)).hasValueSatisfying(c -> assertThat(c).isEqualTo(original));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM health_document_contents", Long.class)).isZero();
    }

    @Test
    void invalidUploadsAreRejected() throws Exception {
        String metadata = json.writeValueAsString(body("Doc", "2026-03-01", Map.of(), Map.of("type", "OUTRO")));
        assertThat(upload(patient, metadata, "virus.pdf", "MZ executavel".getBytes(StandardCharsets.UTF_8)).statusCode()).isEqualTo(422);
        assertThat(upload(patient, metadata, "vazio.pdf", new byte[0]).statusCode()).isEqualTo(422);
        byte[] big = new byte[10 * 1024 * 1024 + 1];
        System.arraycopy("%PDF-".getBytes(StandardCharsets.UTF_8), 0, big, 0, 5);
        assertThat(upload(patient, metadata, "grande.pdf", big).statusCode()).isEqualTo(413);
        assertThat(upload(patient, "{}", "a.pdf", "%PDF-1".getBytes(StandardCharsets.UTF_8)).statusCode()).isEqualTo(400);
        assertThat(upload(login(JOAO, DEMO_PASSWORD).accessToken(), metadata, "a.pdf", "%PDF-1".getBytes(StandardCharsets.UTF_8)).statusCode())
                .isEqualTo(403);
        assertThat(create("documents", patient, Map.of()).status()).as("JSON em vez de multipart").isEqualTo(415);
    }

    // ---- documentação ------------------------------------------------------------------------

    @Test
    void openApiDescribesTheConcreteTypes() throws Exception {
        JsonNode paths = get("/v3/api-docs", null).body().path("paths");
        for (String c : CATEGORIES) {
            assertThat(paths.has("/api/v1/patients/{patient}/" + c)).as(c).isTrue();
        }
        JsonNode docs = get("/v3/api-docs", null).body();
        String request = paths.path("/api/v1/patients/{patient}/medications").path("post").path("requestBody").toString();
        assertThat(request).contains("MedicationDetails");
        assertThat(docs.path("components").path("schemas").toString()).contains("quantityDispensed", "excerpt");
    }
}
