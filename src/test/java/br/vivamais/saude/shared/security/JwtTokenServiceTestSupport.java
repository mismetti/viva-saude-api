package br.vivamais.saude.shared.security;

import br.vivamais.saude.shared.config.AppProperties;

import java.time.Duration;

/** Propriedades de teste reutilizadas pelos testes de unidade. */
public final class JwtTokenServiceTestSupport {

    private JwtTokenServiceTestSupport() {
    }

    public static AppProperties props() {
        return JwtTokenServiceTest.props(JwtTokenServiceTest.SECRET, Duration.ofMinutes(15));
    }
}
