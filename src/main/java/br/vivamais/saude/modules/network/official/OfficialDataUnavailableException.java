package br.vivamais.saude.modules.network.official;

import br.vivamais.saude.shared.exception.ApiException;
import org.springframework.http.HttpStatus;

/** O CNES ou o IBGE não responderam. A mensagem não traz detalhes técnicos. */
public class OfficialDataUnavailableException extends ApiException {

    public OfficialDataUnavailableException(String source) {
        super(HttpStatus.SERVICE_UNAVAILABLE, "OFFICIAL_DATA_UNAVAILABLE",
                "Não foi possível consultar " + source + " agora. Tente novamente em instantes.");
    }
}
