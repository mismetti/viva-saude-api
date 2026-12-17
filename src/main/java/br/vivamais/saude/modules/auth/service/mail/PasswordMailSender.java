package br.vivamais.saude.modules.auth.service.mail;

/**
 * Envio dos e-mails de senha. Nesta etapa não há envio real: veja {@link SimulatedMailbox} (desenvolvimento)
 * e {@link NoopPasswordMailSender} (padrão). Para produção, implemente esta interface com o provedor de e-mail.
 */
public interface PasswordMailSender {

    void send(PasswordMail mail);
}
