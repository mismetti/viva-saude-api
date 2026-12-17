package br.vivamais.saude.modules.auth.service.mail;

import br.vivamais.saude.modules.auth.entity.PasswordResetToken.Purpose;

import java.time.Instant;
import java.util.UUID;

/** Mensagem de redefinição de senha ou de convite, pronta para "envio". */
public record PasswordMail(UUID userId, String to, String recipientName, Purpose purpose, String token,
                           Instant expiresAt) {

    @Override
    public String toString() {
        // Nunca imprime e-mail nem token.
        return "PasswordMail[userId=" + userId + ", purpose=" + purpose + "]";
    }
}
