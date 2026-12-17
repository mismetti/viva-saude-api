package br.vivamais.saude.shared.exception;

import org.springframework.http.HttpStatus;

/** Exceções de uso comum. Cada módulo pode criar as suas estendendo {@link ApiException}. */
public final class Exceptions {

    private Exceptions() {
    }

    public static class NotFoundException extends ApiException {
        public NotFoundException(String resource) {
            super(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND", resource + " não encontrado(a).");
        }
    }

    public static class BusinessRuleException extends ApiException {
        public BusinessRuleException(String code, String message) {
            super(HttpStatus.UNPROCESSABLE_ENTITY, code, message);
        }
    }

    public static class ConflictException extends ApiException {
        public ConflictException(String code, String message) {
            super(HttpStatus.CONFLICT, code, message);
        }
    }
}
