package br.vivamais.saude.modules.auth.service.mail;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Padrão fora do desenvolvimento: não envia nada e registra só o id do usuário (nunca e-mail ou token). */
@Component
@ConditionalOnProperty(name = "app.security.password.simulated-mailbox", havingValue = "false", matchIfMissing = true)
public class NoopPasswordMailSender implements PasswordMailSender {

    private static final Logger log = LoggerFactory.getLogger(NoopPasswordMailSender.class);

    @Override
    public void send(PasswordMail mail) {
        log.info("Envio de e-mail não configurado: mensagem {} para o usuário {} não foi enviada.",
                mail.purpose(), mail.userId());
    }
}
