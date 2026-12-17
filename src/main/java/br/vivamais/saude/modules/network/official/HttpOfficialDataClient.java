package br.vivamais.saude.modules.network.official;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Chamadas HTTP ao CNES e ao IBGE. Só códigos de município e de tipo de unidade vão na URL:
 * nenhuma informação de quem está usando o sistema sai daqui.
 */
@Component
public class HttpOfficialDataClient implements CnesClient, IbgeClient {

    private static final Logger log = LoggerFactory.getLogger(HttpOfficialDataClient.class);

    private final OfficialDataProperties props;
    private final JsonMapper json;
    private final HttpClient http;

    public HttpOfficialDataClient(OfficialDataProperties props, JsonMapper json) {
        this.props = props;
        this.json = json;
        this.http = HttpClient.newBuilder().connectTimeout(props.timeout()).followRedirects(HttpClient.Redirect.NORMAL).build();
    }

    @Override
    public List<CnesEstablishment> establishments(int municipalityCode6, int typeCode, int offset) {
        String url = props.cnesBaseUrl() + "/cnes/estabelecimentos?codigo_municipio=" + municipalityCode6
                + "&codigo_tipo_unidade=" + typeCode + "&status=1&limit=" + PAGE_SIZE + "&offset=" + offset;
        JsonNode items = json.readTree(get(url, "o CNES")).path("estabelecimentos");
        List<CnesEstablishment> out = new ArrayList<>();
        for (JsonNode e : items) {
            out.add(new CnesEstablishment(
                    e.path("codigo_cnes").asInt(),
                    text(e, "nome_fantasia"),
                    e.path("codigo_tipo_unidade").asInt(),
                    text(e, "endereco_estabelecimento"),
                    text(e, "numero_estabelecimento"),
                    text(e, "bairro_estabelecimento"),
                    text(e, "codigo_cep_estabelecimento"),
                    text(e, "numero_telefone_estabelecimento"),
                    number(e, "latitude_estabelecimento_decimo_grau"),
                    number(e, "longitude_estabelecimento_decimo_grau"),
                    text(e, "codigo_identificador_turno_atendimento"),
                    text(e, "descricao_turno_atendimento"),
                    text(e, "estabelecimento_faz_atendimento_ambulatorial_sus"),
                    text(e, "descricao_esfera_administrativa"),
                    e.path("estabelecimento_possui_atendimento_hospitalar").asInt(0) == 1,
                    e.path("estabelecimento_possui_centro_cirurgico").asInt(0) == 1,
                    e.path("estabelecimento_possui_centro_obstetrico").asInt(0) == 1,
                    e.path("estabelecimento_possui_centro_neonatal").asInt(0) == 1,
                    e.path("codigo_municipio").asInt(municipalityCode6),
                    date(text(e, "data_atualizacao"))));
        }
        return out;
    }

    @Override
    public String statesGeoJson() {
        return get(props.ibgeBaseUrl() + "/api/v3/malhas/paises/BR?formato=application/vnd.geo%2Bjson"
                + "&intrarregiao=UF&qualidade=minima", "o IBGE");
    }

    @Override
    public String municipalitiesGeoJson(int stateCode) {
        return get(props.ibgeBaseUrl() + "/api/v3/malhas/estados/" + stateCode + "?formato=application/vnd.geo%2Bjson"
                + "&intrarregiao=municipio&qualidade=minima", "o IBGE");
    }

    @Override
    public Map<Integer, String> municipalityNames(int stateCode) {
        JsonNode list = json.readTree(get(props.ibgeBaseUrl() + "/api/v1/localidades/estados/" + stateCode + "/municipios", "o IBGE"));
        Map<Integer, String> out = new LinkedHashMap<>();
        for (JsonNode m : list) {
            out.put(m.path("id").asInt(), m.path("nome").asString());
        }
        return out;
    }

    private String get(String url, String source) {
        HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                .timeout(props.timeout())
                .header("Accept", "application/json")
                .header("User-Agent", "VIVA-Saude-API")
                .GET().build();
        try {
            HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() / 100 != 2) {
                log.warn("Fonte oficial respondeu {} ({})", res.statusCode(), source);
                throw new OfficialDataUnavailableException(source);
            }
            return res.body();
        } catch (IOException e) {
            log.warn("Falha ao consultar fonte oficial ({}): {}", source, e.getClass().getSimpleName());
            throw new OfficialDataUnavailableException(source);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new OfficialDataUnavailableException(source);
        }
    }

    private static String text(JsonNode n, String field) {
        JsonNode v = n.path(field);
        return v.isNull() || v.isMissingNode() ? null : v.asString();
    }

    private static Double number(JsonNode n, String field) {
        JsonNode v = n.path(field);
        return v.isNumber() ? v.asDouble() : null;
    }

    private static LocalDate date(String s) {
        if (s == null || s.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(s.trim().substring(0, Math.min(10, s.trim().length())));
        } catch (DateTimeParseException e) {
            return null;
        }
    }
}
