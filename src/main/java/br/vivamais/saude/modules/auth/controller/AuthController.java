package br.vivamais.saude.modules.auth.controller;

import br.vivamais.saude.modules.auth.dto.AuthDtos.ForgotPasswordRequest;
import br.vivamais.saude.modules.auth.dto.AuthDtos.LoginRequest;
import br.vivamais.saude.modules.auth.dto.AuthDtos.MessageResponse;
import br.vivamais.saude.modules.auth.dto.AuthDtos.RegisterRequest;
import br.vivamais.saude.modules.auth.dto.AuthDtos.ResetPasswordRequest;
import br.vivamais.saude.modules.auth.dto.AuthDtos.TokenResponse;
import br.vivamais.saude.modules.auth.dto.UserDtos.UserResponse;
import br.vivamais.saude.modules.auth.service.AuthService;
import br.vivamais.saude.modules.auth.service.AuthService.AuthResult;
import br.vivamais.saude.modules.auth.service.PasswordService;
import br.vivamais.saude.modules.auth.service.SessionService.InvalidRefreshTokenException;
import br.vivamais.saude.shared.api.ApiError;
import br.vivamais.saude.shared.api.ApiResponse;
import br.vivamais.saude.shared.config.OpenApiConfig;
import br.vivamais.saude.shared.security.ClientIp;
import br.vivamais.saude.shared.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Autenticação", description = """
        Cadastro, login, renovação e encerramento de sessão, recuperação de senha. \
        O access token (JWT, 15 min) vai no corpo; o refresh token vai só no cookie HttpOnly `vs_refresh`.""")
public class AuthController {

    private final AuthService auth;
    private final PasswordService passwords;
    private final RefreshCookie cookie;

    public AuthController(AuthService auth, PasswordService passwords, RefreshCookie cookie) {
        this.auth = auth;
        this.passwords = passwords;
        this.cookie = cookie;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Cadastrar paciente", description = """
            Público. Cria sempre uma conta de **PACIENTE** (o perfil nunca vem do cliente). Valida CPF \
            (dígitos verificadores), e-mail, senha (8+ caracteres com letras e números) e aceite do aviso de \
            privacidade. E-mail ou CPF já cadastrados → 409 com mensagem que não revela qual dos dois. \
            Depois do cadastro, faça login.""")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "Conta criada"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "Campos inválidos"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "E-mail ou CPF já cadastrado")})
    public ApiResponse<UserResponse> register(@Valid @RequestBody RegisterRequest request, HttpServletRequest http) {
        return ApiResponse.ok(auth.register(request, ClientIp.of(http)));
    }

    @PostMapping("/login")
    @Operation(summary = "Entrar", description = """
            Público. Devolve o access token no corpo e grava o refresh token no cookie HttpOnly. Mesma resposta \
            (401 INVALID_CREDENTIALS) para e-mail inexistente, senha errada, conta inativa ou bloqueada. \
            Após 5 erros seguidos a conta fica bloqueada por 15 minutos (configurável).""")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Autenticado",
                    headers = @Header(name = HttpHeaders.SET_COOKIE, description = "vs_refresh=...; HttpOnly; SameSite=Strict; Path=/api/v1/auth")),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Credenciais inválidas")})
    public ResponseEntity<ApiResponse<TokenResponse>> login(@Valid @RequestBody LoginRequest request,
                                                            HttpServletRequest http) {
        return withCookie(auth.login(request, ClientIp.of(http)));
    }

    @PostMapping("/refresh")
    @Operation(summary = "Renovar o access token", description = """
            Público, usa o cookie `vs_refresh` (envie com `credentials: 'include'`). Cada refresh token vale uma \
            única vez: a resposta traz um novo access token e troca o cookie. Reapresentar um refresh token já \
            usado é tratado como roubo e encerra a sessão inteira.""")
    @Parameter(name = "vs_refresh", in = ParameterIn.COOKIE, description = "Refresh token (definido pelo login)")
    public ResponseEntity<ApiResponse<TokenResponse>> refresh(HttpServletRequest http) {
        try {
            return withCookie(auth.refresh(cookie.read(http), ClientIp.of(http)));
        } catch (InvalidRefreshTokenException e) {
            // Sessão inválida: além do 401, apaga o cookie no navegador.
            return ResponseEntity.status(e.getStatus()).header(HttpHeaders.SET_COOKIE, cookie.clear())
                    .body(ApiResponse.failure(new ApiError(e.getCode(), e.getMessage(), e.getStatus().value(),
                            http.getRequestURI())));
        }
    }

    @PostMapping("/logout")
    @Operation(summary = "Sair", description = """
            Encerra a sessão atual: o access token e os refresh tokens dela deixam de valer na hora. Aceita o \
            access token (Authorization) ou só o cookie de refresh. Sempre responde 200 e apaga o cookie.""")
    @SecurityRequirement(name = OpenApiConfig.BEARER)
    public ResponseEntity<ApiResponse<MessageResponse>> logout(@AuthenticationPrincipal Jwt jwt, HttpServletRequest http) {
        auth.logout(jwt == null ? null : CurrentUser.from(jwt), cookie.read(http), ClientIp.of(http));
        return ResponseEntity.ok().header(HttpHeaders.SET_COOKIE, cookie.clear())
                .body(ApiResponse.ok(new MessageResponse("Sessão encerrada.")));
    }

    @PostMapping("/logout-all")
    @Operation(summary = "Sair de todos os dispositivos", description = "Autenticado. Encerra todas as sessões do usuário.")
    @SecurityRequirement(name = OpenApiConfig.BEARER)
    public ResponseEntity<ApiResponse<MessageResponse>> logoutAll(@AuthenticationPrincipal Jwt jwt, HttpServletRequest http) {
        int n = auth.logoutAll(CurrentUser.from(jwt), ClientIp.of(http));
        return ResponseEntity.ok().header(HttpHeaders.SET_COOKIE, cookie.clear())
                .body(ApiResponse.ok(new MessageResponse(n + " sessão(ões) encerrada(s).")));
    }

    @PostMapping("/password/forgot")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Operation(summary = "Esqueci minha senha (simulado)", description = """
            Público. Responde sempre 202 com a mesma mensagem, exista ou não a conta. **Nesta etapa não há envio \
            de e-mail**: no perfil local, o código aparece na caixa simulada `GET /api/v1/dev/mailbox?email=`. \
            O código vale 30 minutos e só uma vez; um novo pedido invalida os anteriores.""")
    public ApiResponse<MessageResponse> forgot(@Valid @RequestBody ForgotPasswordRequest request, HttpServletRequest http) {
        return ApiResponse.ok(new MessageResponse(passwords.forgot(request.email(), ClientIp.of(http))));
    }

    @PostMapping("/password/reset")
    @Operation(summary = "Redefinir senha com o código", description = """
            Público. Usa o código de redefinição (ou de convite) e define a nova senha. Todas as sessões abertas \
            da conta são encerradas.""")
    public ApiResponse<MessageResponse> reset(@Valid @RequestBody ResetPasswordRequest request, HttpServletRequest http) {
        passwords.reset(request, ClientIp.of(http));
        return ApiResponse.ok(new MessageResponse("Senha redefinida. Entre com a nova senha."));
    }

    @GetMapping("/me")
    @Operation(summary = "Usuário autenticado", description = "Resumo do usuário do token, com perfil e permissões.")
    @SecurityRequirement(name = OpenApiConfig.BEARER)
    public ApiResponse<UserResponse> me(@AuthenticationPrincipal Jwt jwt) {
        return ApiResponse.ok(auth.me(CurrentUser.from(jwt).id()));
    }

    private ResponseEntity<ApiResponse<TokenResponse>> withCookie(AuthResult result) {
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie.issue(result.refreshToken(), result.refreshExpiresAt()))
                .body(ApiResponse.ok(result.body()));
    }
}
