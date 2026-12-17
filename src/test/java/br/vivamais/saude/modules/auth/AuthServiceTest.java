package br.vivamais.saude.modules.auth;

import br.vivamais.saude.modules.auth.dto.AuthDtos.LoginRequest;
import br.vivamais.saude.modules.auth.dto.AuthDtos.RegisterRequest;
import br.vivamais.saude.modules.auth.entity.Role;
import br.vivamais.saude.modules.auth.entity.User;
import br.vivamais.saude.modules.auth.mapper.UserMapper;
import br.vivamais.saude.modules.auth.repository.UserRepository;
import br.vivamais.saude.modules.auth.service.AuthService;
import br.vivamais.saude.modules.auth.service.AuthService.AuthResult;
import br.vivamais.saude.modules.auth.service.AuthService.InvalidCredentialsException;
import br.vivamais.saude.modules.auth.service.SessionService;
import br.vivamais.saude.modules.auth.service.SessionService.OpenedSession;
import br.vivamais.saude.modules.privacy.entity.AuditAction;
import br.vivamais.saude.modules.privacy.entity.AuditOutcome;
import br.vivamais.saude.modules.privacy.service.AuditService;
import br.vivamais.saude.modules.privacy.service.AuditService.AuditEntry;
import br.vivamais.saude.shared.exception.Exceptions.ConflictException;
import br.vivamais.saude.shared.exception.Exceptions.NotFoundException;
import br.vivamais.saude.shared.security.JwtTokenService;
import br.vivamais.saude.shared.security.JwtTokenService.IssuedToken;
import br.vivamais.saude.shared.security.JwtTokenServiceTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AuthServiceTest {

    static final Instant NOW = Instant.parse("2026-12-17T12:00:00Z");

    @Mock UserRepository users;
    @Mock PasswordEncoder passwordEncoder;
    @Mock JwtTokenService tokens;
    @Mock SessionService sessions;
    @Mock AuditService audit;

    AuthService service;
    User marina;
    UUID sid = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        when(passwordEncoder.encode(anyString())).thenReturn("$guard");
        service = new AuthService(users, passwordEncoder, tokens, sessions, new UserMapper(), audit,
                Clock.fixed(NOW, ZoneOffset.UTC), JwtTokenServiceTestSupport.props());
        marina = new User("marina.alves@exemplo.com", "$hash", "Marina Alves", Role.PACIENTE);
        marina.setId(UUID.fromString("11111111-1111-1111-1111-111111111111"));
        when(sessions.open(any(), any())).thenReturn(new OpenedSession(sid, "refresh-raw", NOW.plus(Duration.ofDays(7))));
        when(tokens.issue(any(), any(), any(), any())).thenReturn(new IssuedToken("jwt-token", 900));
    }

    @Test
    @DisplayName("login correto: access token no corpo, refresh separado (cookie), sessão aberta e auditoria")
    void loginSuccess() {
        when(users.findByEmailIgnoreCase("marina.alves@exemplo.com")).thenReturn(Optional.of(marina));
        when(passwordEncoder.matches("Demo@12345", "$hash")).thenReturn(true);

        AuthResult r = service.login(new LoginRequest(" marina.alves@exemplo.com ", "Demo@12345"), "10.0.0.1");

        assertThat(r.body().accessToken()).isEqualTo("jwt-token");
        assertThat(r.body().tokenType()).isEqualTo("Bearer");
        assertThat(r.body().user().role()).isEqualTo(Role.PACIENTE);
        assertThat(r.refreshToken()).isEqualTo("refresh-raw");
        assertThat(r.toString()).doesNotContain("jwt-token", "refresh-raw");
        verify(tokens).issue(marina.getId(), "PACIENTE", "Marina Alves", sid);
        assertThat(marina.getLastLoginAt()).isEqualTo(NOW);

        ArgumentCaptor<AuditEntry> entry = ArgumentCaptor.forClass(AuditEntry.class);
        verify(audit).record(entry.capture());
        assertThat(entry.getValue().action()).isEqualTo(AuditAction.LOGIN);
        assertThat(entry.getValue().outcome()).isEqualTo(AuditOutcome.SUCCESS);
    }

    @Test
    @DisplayName("senha errada: 401 genérico, conta a tentativa, sem sessão nem token")
    void wrongPassword() {
        when(users.findByEmailIgnoreCase(anyString())).thenReturn(Optional.of(marina));
        when(passwordEncoder.matches("errada", "$hash")).thenReturn(false);

        assertThatThrownBy(() -> service.login(new LoginRequest("marina.alves@exemplo.com", "errada"), null))
                .isInstanceOf(InvalidCredentialsException.class)
                .hasMessage("E-mail ou senha incorretos.");

        verify(users).registerFailedLogin(eq(marina.getId()), eq(5), eq(NOW.plus(Duration.ofMinutes(15))));
        verify(sessions, never()).open(any(), any());
        verify(tokens, never()).issue(any(), any(), any(), any());
    }

    @Test
    @DisplayName("e-mail inexistente: mesma resposta e o hash ainda é comparado (tempo constante)")
    void unknownEmail() {
        when(users.findByEmailIgnoreCase(anyString())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.login(new LoginRequest("ninguem@exemplo.com", "qualquer"), null))
                .isInstanceOf(InvalidCredentialsException.class);
        verify(passwordEncoder).matches("qualquer", "$guard");
    }

    @Test
    @DisplayName("conta inativa ou bloqueada não entra, mesmo com senha correta")
    void inactiveOrLocked() {
        when(users.findByEmailIgnoreCase(anyString())).thenReturn(Optional.of(marina));
        when(passwordEncoder.matches("Demo@12345", "$hash")).thenReturn(true);

        marina.deactivate();
        assertThatThrownBy(() -> service.login(new LoginRequest("marina.alves@exemplo.com", "Demo@12345"), null))
                .isInstanceOf(InvalidCredentialsException.class);

        verify(sessions, never()).open(any(), any());
        verify(users, never()).registerFailedLogin(any(), anyInt(), any());
    }

    @Test
    @DisplayName("cadastro sempre cria PACIENTE, com CPF e telefone normalizados e senha com hash")
    void registerCreatesPatient() {
        when(passwordEncoder.encode("Senha@2026")).thenReturn("$new");
        when(users.save(any())).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(UUID.randomUUID());
            return u;
        });

        var r = service.register(new RegisterRequest(" Lucas Martins ", "Lucas@Exemplo.com", "529.982.247-25",
                "Senha@2026", "(81) 98888-7777", null, true), null);

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(users).save(saved.capture());
        assertThat(saved.getValue().getRole()).isEqualTo(Role.PACIENTE);
        assertThat(saved.getValue().getCpf()).isEqualTo("52998224725");
        assertThat(saved.getValue().getPhone()).isEqualTo("81988887777");
        assertThat(saved.getValue().getPasswordHash()).isEqualTo("$new");
        assertThat(saved.getValue().getEmail()).isEqualTo("lucas@exemplo.com");
        assertThat(r.role()).isEqualTo(Role.PACIENTE);
    }

    @Test
    @DisplayName("cadastro com e-mail ou CPF repetido: 409 sem dizer qual")
    void registerDuplicate() {
        when(users.existsByCpf("52998224725")).thenReturn(true);

        assertThatThrownBy(() -> service.register(new RegisterRequest("Lucas", "novo@exemplo.com", "52998224725",
                "Senha@2026", null, null, true), null))
                .isInstanceOf(ConflictException.class)
                .hasMessageNotContaining("CPF");
        verify(users, never()).save(any());
    }

    @Test
    @DisplayName("e-mail é normalizado na criação do usuário")
    void emailIsNormalized() {
        assertThat(new User("  Marina.Alves@Exemplo.COM ", "$h", "Marina", Role.PACIENTE).getEmail())
                .isEqualTo("marina.alves@exemplo.com");
    }

    @Test
    @DisplayName("toString do usuário não expõe hash, CPF nem e-mail")
    void userToStringHidesSensitiveData() {
        marina.setPersonalData("52998224725", "81988887777", null);
        assertThat(marina.toString()).doesNotContain("$hash", "52998224725", "marina.alves", "81988887777");
    }

    @Test
    @DisplayName("/me de usuário removido responde 404")
    void meNotFound() {
        UUID id = UUID.randomUUID();
        when(users.findById(id)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.me(id)).isInstanceOf(NotFoundException.class);
    }
}
