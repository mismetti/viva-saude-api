package br.vivamais.saude.shared.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Documentação OpenAPI em /v3/api-docs e Swagger UI em /swagger-ui.html (desligado no perfil prod). */
@Configuration
public class OpenApiConfig {

    public static final String BEARER = "bearerAuth";

    @Bean
    OpenAPI vivaSaudeOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("VIVA+ Saúde API")
                        .version("v1")
                        .description("""
                                API da plataforma VIVA+ Saúde. Todas as respostas usam o envelope \
                                `{ success, data | error, timestamp }`.

                                **Autenticação:** `POST /api/v1/auth/login` devolve o access token (JWT, 15 min) \
                                no corpo e grava o refresh token no cookie HttpOnly `vs_refresh`. Envie \
                                `Authorization: Bearer <token>` nos endpoints protegidos e renove com \
                                `POST /api/v1/auth/refresh` (cookie, uso único). `POST /api/v1/auth/logout` \
                                invalida a sessão na hora.

                                **Perfis:** PACIENTE (só os próprios dados), PROFISSIONAL_SAUDE (pacientes com \
                                autorização de atendimento ativa), GESTOR (indicadores agregados) e ADMIN \
                                (usuários, autorizações e configurações). Ids de paciente enviados pelo cliente \
                                nunca decidem permissão: ela é verificada no servidor a partir do token.

                                **Erros de acesso:** 401 `UNAUTHENTICATED` (sem token, token vencido ou sessão \
                                encerrada), 403 `ACCESS_DENIED` (perfil sem permissão), 403 \
                                `PATIENT_ACCESS_DENIED` (dados de outro paciente).""")
                        .license(new License().name("Uso interno — protótipo")))
                .components(new Components().addSecuritySchemes(BEARER, new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP)
                        .scheme("bearer")
                        .bearerFormat("JWT")));
    }
}
