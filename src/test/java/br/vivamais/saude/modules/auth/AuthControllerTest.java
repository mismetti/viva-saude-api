package br.vivamais.saude.modules.auth;

import br.vivamais.saude.modules.auth.controller.AuthController;
import br.vivamais.saude.modules.auth.controller.RefreshCookie;
import br.vivamais.saude.modules.auth.service.AuthService;
import br.vivamais.saude.modules.auth.service.AuthService.InvalidCredentialsException;
import br.vivamais.saude.modules.auth.service.PasswordService;
import br.vivamais.saude.shared.exception.GlobalExceptionHandler;
import br.vivamais.saude.shared.security.JwtTokenServiceTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Clock;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class AuthControllerTest {

    @Mock AuthService service;
    @Mock PasswordService passwords;
    MockMvc mvc;

    @BeforeEach
    void setUp() {
        RefreshCookie cookie = new RefreshCookie(JwtTokenServiceTestSupport.props(), Clock.systemUTC());
        mvc = MockMvcBuilders.standaloneSetup(new AuthController(service, passwords, cookie))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void invalidBodyReturnsFieldErrorsAndDoesNotCallService() throws Exception {
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"nao-e-email\",\"password\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.fields[*].field", containsInAnyOrder("email", "password")));
        verifyNoInteractions(service);
    }

    @Test
    void registerValidatesCpfEmailPasswordAndTerms() throws Exception {
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Lucas","email":"lucas@x","cpf":"123.456.789-00",
                                 "password":"semnumero","acceptTerms":false}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.fields[*].field",
                        containsInAnyOrder("email", "cpf", "password", "acceptTerms")));
        verifyNoInteractions(service);
    }

    @Test
    void emptyBodyIs400() throws Exception {
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("MALFORMED_REQUEST"));
    }

    @Test
    void wrongCredentialsIs401WithGenericMessage() throws Exception {
        when(service.login(any(), any())).thenThrow(new InvalidCredentialsException());

        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"marina.alves@exemplo.com\",\"password\":\"errada\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("INVALID_CREDENTIALS"))
                .andExpect(jsonPath("$.error.message").value("E-mail ou senha incorretos."));
    }

    @Test
    void refreshWithoutCookieIs401AndClearsCookie() throws Exception {
        when(service.refresh(any(), any())).thenThrow(new br.vivamais.saude.modules.auth.service.SessionService.InvalidRefreshTokenException());

        mvc.perform(post("/api/v1/auth/refresh"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("INVALID_REFRESH_TOKEN"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
                        .string("Set-Cookie", org.hamcrest.Matchers.containsString("Max-Age=0")));
    }
}
