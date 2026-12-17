package br.vivamais.saude.modules.auth.service.mail;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Locale;

/**
 * Caixa de e-mail simulada, em memória, só para desenvolvimento (estilo MailHog).
 * As mensagens podem ser lidas em {@code GET /api/v1/dev/mailbox?email=...}.
 * Recusa-se a subir no perfil {@code prod}.
 */
@Component
@ConditionalOnProperty(name = "app.security.password.simulated-mailbox", havingValue = "true")
public class SimulatedMailbox implements PasswordMailSender {

    private static final Logger log = LoggerFactory.getLogger(SimulatedMailbox.class);
    private static final int CAPACITY = 200;

    private final Deque<Message> messages = new ArrayDeque<>();

    public SimulatedMailbox(Environment env) {
        if (env.acceptsProfiles(Profiles.of("prod"))) {
            throw new IllegalStateException("A caixa de e-mail simulada não pode ser usada no perfil prod.");
        }
    }

    @Override
    public synchronized void send(PasswordMail mail) {
        String subject = switch (mail.purpose()) {
            case RESET -> "VIVA+ Saúde: redefinição de senha";
            case INVITATION -> "VIVA+ Saúde: convite para criar sua senha";
        };
        String body = """
                Olá, %s.
                Use o código abaixo em POST /api/v1/auth/password/reset para definir sua senha.
                Código: %s
                Válido até %s. Se não foi você quem pediu, ignore esta mensagem.""".formatted(
                mail.recipientName(), mail.token(), mail.expiresAt());
        if (messages.size() >= CAPACITY) {
            messages.removeLast();
        }
        messages.addFirst(new Message(mail.to(), subject, body, mail.purpose().name(), mail.token(), Instant.now()));
        log.info("E-mail simulado ({}) registrado para o usuário {}.", mail.purpose(), mail.userId());
    }

    /** Mensagens para um endereço, da mais recente para a mais antiga. */
    public synchronized List<Message> inbox(String email) {
        String normalized = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
        return messages.stream().filter(m -> m.to().equalsIgnoreCase(normalized)).toList();
    }

    public record Message(String to, String subject, String body, String purpose, String token, Instant sentAt) {
        @Override
        public String toString() {
            return "Message[purpose=" + purpose + "]";
        }
    }
}
