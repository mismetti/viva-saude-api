package br.vivamais.saude.modules.patient.controller;

import br.vivamais.saude.shared.security.CurrentUser;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.UUID;

/**
 * Paciente indicado na rota: um UUID ou {@code me} (o usuário do token). Diz só qual paciente se quer ver;
 * a permissão é sempre decidida pela PatientAccessPolicy.
 */
@Schema(type = "string", description = "Id do paciente ou \"me\"", example = "me")
public record PatientRef(UUID id) {

    /** Usado pelo Spring para converter a variável da rota; valor inválido responde 400. */
    public static PatientRef valueOf(String raw) {
        return new PatientRef("me".equals(raw) ? null : UUID.fromString(raw));
    }

    public UUID resolve(CurrentUser user) {
        return id == null ? user.id() : id;
    }
}
