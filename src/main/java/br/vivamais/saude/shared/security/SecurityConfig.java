package br.vivamais.saude.shared.security;

import br.vivamais.saude.modules.auth.entity.Permission;
import br.vivamais.saude.shared.config.AppProperties;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;
import java.util.Set;

/**
 * API stateless com JWT + sessão no servidor (para logout imediato).
 * <p>Público: cadastro, login, renovação, logout, recuperação de senha, rede de saúde, ajuda em crises,
 * documentação e health check. Todo o resto exige token.</p>
 * <p>Autorização em duas camadas: regras por URL aqui (defesa em profundidade) e
 * {@code @PreAuthorize} em cada endpoint. A posse de dados de paciente é verificada nos serviços
 * ({@code PatientAccessPolicy}), sempre a partir do usuário do token.</p>
 */
@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    public static final String[] PUBLIC_DOCS = {"/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html", "/actuator/health"};

    /** Endpoints de autenticação públicos. Neles um cabeçalho Authorization (ex.: token vencido) é ignorado. */
    static final Set<String> PUBLIC_AUTH_POSTS = Set.of(
            "/api/v1/auth/register",
            "/api/v1/auth/login",
            "/api/v1/auth/refresh",
            "/api/v1/auth/password/forgot",
            "/api/v1/auth/password/reset");

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, JsonSecurityHandlers handlers) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)  // autenticação por cabeçalho; o cookie de refresh é SameSite e o CORS recusa origens fora da lista
                .cors(cors -> {})
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.POST, PUBLIC_AUTH_POSTS.toArray(String[]::new)).permitAll()
                        // Logout funciona com o access token OU só com o cookie de refresh.
                        .requestMatchers(HttpMethod.POST, "/api/v1/auth/logout").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/crisis/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/health-units/**").permitAll()
                        // Caixa de e-mail simulada: o controller só existe com app.security.password.simulated-mailbox=true.
                        .requestMatchers(HttpMethod.GET, "/api/v1/dev/mailbox").permitAll()
                        .requestMatchers(PUBLIC_DOCS).permitAll()
                        // Defesa em profundidade: as mesmas regras também estão nos endpoints.
                        .requestMatchers("/api/v1/admin/**").hasRole("ADMIN")
                        .requestMatchers("/api/v1/indicators/health").hasAuthority(Permission.HEALTH_INDICATORS_READ.name())
                        .requestMatchers("/api/v1/indicators/**").hasAuthority(Permission.INDICATORS_READ.name())
                        .anyRequest().authenticated())
                .oauth2ResourceServer(rs -> rs
                        .bearerTokenResolver(bearerTokenResolver())
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter()))
                        .authenticationEntryPoint(handlers)
                        .accessDeniedHandler(handlers))
                .exceptionHandling(ex -> ex.authenticationEntryPoint(handlers).accessDeniedHandler(handlers))
                .headers(h -> h.referrerPolicy(r -> r.policy(ReferrerPolicy.NO_REFERRER)));
        return http.build();
    }

    /** Claim "role" → ROLE_&lt;PERFIL&gt; + permissões do perfil (definidas no servidor). */
    static JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(new RoleAuthoritiesConverter());
        return converter;
    }

    /** Não tenta validar Bearer nos endpoints públicos de autenticação (evita 401 com token vencido no /refresh). */
    static BearerTokenResolver bearerTokenResolver() {
        DefaultBearerTokenResolver delegate = new DefaultBearerTokenResolver();
        return (HttpServletRequest request) -> {
            String path = request.getRequestURI().substring(request.getContextPath().length());
            if (HttpMethod.POST.matches(request.getMethod()) && PUBLIC_AUTH_POSTS.contains(path)) {
                return null;
            }
            return delegate.resolve(request);
        };
    }

    @Bean
    PasswordEncoder passwordEncoder(AppProperties props) {
        return new BCryptPasswordEncoder(props.security().password().bcryptStrength());
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource(AppProperties props) {
        CorsConfiguration cfg = new CorsConfiguration();
        cfg.setAllowedOrigins(props.security().cors().allowedOrigins());
        cfg.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        cfg.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        // Necessário para o navegador enviar o cookie HttpOnly de refresh (origens explícitas, nunca "*").
        cfg.setAllowCredentials(true);
        cfg.setMaxAge(3600L);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", cfg);
        return source;
    }
}
