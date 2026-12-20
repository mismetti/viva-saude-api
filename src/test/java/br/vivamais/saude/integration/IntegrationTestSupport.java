package br.vivamais.saude.integration;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Base dos testes de integração: um único PostGIS (Testcontainers 2) e um único contexto Spring para
 * todas as classes. Pulados automaticamente quando não há Docker.
 * <p>BCrypt com custo 4 só aqui, para os testes não ficarem lentos.</p>
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"app.security.password.bcrypt-strength=4",
                // Sem internet nos testes: CNES e IBGE desligados (há um teste próprio com clientes falsos).
                "app.official-data.enabled=false",
                // Arquivos dos documentos numa pasta descartável dentro de target/.
                "app.documents.local-dir=target/test-documents"})
@ActiveProfiles("local")
@Testcontainers(disabledWithoutDocker = true)
abstract class IntegrationTestSupport {

    static final String DEMO_PASSWORD = "Demo@12345";
    static final String MARINA = "marina.alves@exemplo.com";
    static final String JOAO = "joao.pereira@exemplo.com";
    static final String ANA = "ana.ribeiro@exemplo.gov.br";
    static final String ROBERTO = "roberto.campos@exemplo.gov.br";
    static final String CAMILA = "camila.souza@exemplo.gov.br";
    static final String MARINA_ID = "11111111-1111-1111-1111-111111111111";
    static final String JOAO_ID = "44444444-4444-4444-4444-444444444444";
    static final String ANA_ID = "22222222-2222-2222-2222-222222222222";

    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(
            DockerImageName.parse("postgis/postgis:16-3.4").asCompatibleSubstituteFor("postgres"));

    static {
        if (DockerClientFactory.instance().isDockerAvailable()) {
            POSTGRES.start(); // um contêiner para todas as classes; o Ryuk o encerra no fim
        }
    }

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        r.add("spring.datasource.username", POSTGRES::getUsername);
        r.add("spring.datasource.password", POSTGRES::getPassword);
    }

    static final HttpClient HTTP = HttpClient.newHttpClient();

    @Value("${local.server.port}") int port;
    @Autowired JsonMapper json;
    @Autowired JdbcTemplate jdbc;

    /** Resposta: status, corpo JSON, corpo bruto e o valor do cookie de refresh (se houver Set-Cookie). */
    record Res(int status, JsonNode body, String raw, String refreshCookie, List<String> setCookies) {
        JsonNode data() {
            return body.path("data");
        }

        String errorCode() {
            return body.path("error").path("code").asString();
        }
    }

    /** Sessão de teste: access token + refresh token, como o navegador guardaria. */
    record Session(String accessToken, String refreshToken, JsonNode user) {
    }

    Session login(String email, String password) throws Exception {
        Res r = post("/api/v1/auth/login", Map.of("email", email, "password", password), null, null);
        assertThat(r.status()).as("login de %s: %s", email, r.raw()).isEqualTo(200);
        return new Session(r.data().path("accessToken").asString(), r.refreshCookie(), r.data().path("user"));
    }

    Res get(String path, String token) throws Exception {
        return send(request(path, token, null).GET().build());
    }

    Res delete(String path, String token) throws Exception {
        return send(request(path, token, null).DELETE().build());
    }

    Res post(String path, Object body, String token, String refreshCookie) throws Exception {
        return send(request(path, token, refreshCookie)
                .POST(body == null ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)))
                .build());
    }

    /** POST como o navegador faria a partir de um site (cabeçalho Origin). Devolve só o status HTTP. */
    int postFromOrigin(String path, String origin, String refreshCookie) throws Exception {
        HttpRequest req = request(path, null, refreshCookie).header("Origin", origin)
                .POST(HttpRequest.BodyPublishers.noBody()).build();
        return HTTP.send(req, HttpResponse.BodyHandlers.discarding()).statusCode();
    }

    Res put(String path, Object body, String token) throws Exception {
        return send(request(path, token, null)
                .PUT(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body))).build());
    }

    Res patch(String path, Object body, String token) throws Exception {
        return send(request(path, token, null)
                .method("PATCH", HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body))).build());
    }

    private HttpRequest.Builder request(String path, String token, String refreshCookie) {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json");
        if (token != null) {
            b.header("Authorization", "Bearer " + token);
        }
        if (refreshCookie != null) {
            b.header("Cookie", "vs_refresh=" + refreshCookie);
        }
        return b;
    }

    private Res send(HttpRequest request) throws Exception {
        HttpResponse<String> r = HTTP.send(request, HttpResponse.BodyHandlers.ofString());
        List<String> cookies = r.headers().allValues("Set-Cookie");
        String refresh = cookies.stream().filter(c -> c.startsWith("vs_refresh="))
                .map(c -> c.substring("vs_refresh=".length(), c.indexOf(';')))
                .filter(v -> !v.isEmpty()).findFirst().orElse(null);
        JsonNode body = r.body() == null || r.body().isBlank() ? json.createObjectNode() : json.readTree(r.body());
        return new Res(r.statusCode(), body, r.body(), refresh, cookies);
    }

    /** CPF aleatório com dígitos verificadores válidos. */
    static String randomCpf() {
        int[] d = new int[11];
        for (int i = 0; i < 9; i++) {
            d[i] = ThreadLocalRandom.current().nextInt(10);
        }
        d[0] = 1 + ThreadLocalRandom.current().nextInt(9);
        for (int n = 9; n <= 10; n++) {
            int sum = 0;
            for (int i = 0; i < n; i++) {
                sum += d[i] * (n + 1 - i);
            }
            int r = (sum * 10) % 11;
            d[n] = r == 10 ? 0 : r;
        }
        StringBuilder sb = new StringBuilder();
        for (int v : d) {
            sb.append(v);
        }
        return sb.toString();
    }

    static String randomEmail() {
        return "teste." + java.util.UUID.randomUUID().toString().substring(0, 8) + "@exemplo.com";
    }

    /** Cadastra um paciente novo e devolve o e-mail (senha: Senha@2026). */
    String registerPatient() throws Exception {
        String email = randomEmail();
        Res r = post("/api/v1/auth/register", Map.of(
                "fullName", "Paciente de Teste",
                "email", email,
                "cpf", randomCpf(),
                "password", "Senha@2026",
                "acceptTerms", true), null, null);
        assertThat(r.status()).as(r.raw()).isEqualTo(201);
        return email;
    }
}
