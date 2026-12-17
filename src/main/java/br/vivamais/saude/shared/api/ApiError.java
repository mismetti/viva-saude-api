package br.vivamais.saude.shared.api;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

/**
 * Detalhe de erro. {@code code} é estável e legível por máquina (o frontend traduz/decide por ele);
 * {@code message} é uma frase segura para exibir — nunca contém stack trace nem dado sensível.
 */
@JsonInclude(JsonInclude.Include.NON_EMPTY)
public record ApiError(String code, String message, int status, String path, List<FieldViolation> fields) {

    public ApiError(String code, String message, int status, String path) {
        this(code, message, status, path, List.of());
    }

    public record FieldViolation(String field, String message) {
    }
}
