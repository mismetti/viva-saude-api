package br.vivamais.saude.modules.auth.controller;

import br.vivamais.saude.modules.auth.service.mail.SimulatedMailbox;
import br.vivamais.saude.modules.auth.service.mail.SimulatedMailbox.Message;
import br.vivamais.saude.shared.api.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Caixa de e-mail simulada. Existe só com {@code app.security.password.simulated-mailbox=true}
 * (padrão apenas no perfil local) e nunca no perfil prod.
 */
@RestController
@RequestMapping("/api/v1/dev/mailbox")
@ConditionalOnProperty(name = "app.security.password.simulated-mailbox", havingValue = "true")
@Tag(name = "Desenvolvimento", description = "Apenas no perfil local. Substitui o envio real de e-mail nesta etapa.")
public class DevMailboxController {

    private final SimulatedMailbox mailbox;

    public DevMailboxController(SimulatedMailbox mailbox) {
        this.mailbox = mailbox;
    }

    @GetMapping
    @Operation(summary = "Ler e-mails simulados", description = """
            Mensagens de redefinição de senha e convite enviadas para o endereço, da mais recente para a mais \
            antiga. Público por ser ferramenta de desenvolvimento (como o MailHog); desligado fora do perfil local.""")
    public ApiResponse<List<Message>> inbox(@RequestParam @NotBlank @Email String email) {
        return ApiResponse.ok(mailbox.inbox(email));
    }
}
