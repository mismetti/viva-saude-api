package br.vivamais.saude.shared.exception;

import org.springframework.http.HttpStatus;

/** Exceção de domínio com status HTTP e código estável. Base de todas as exceções de negócio. */
public class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final String code;

    public ApiException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getCode() {
        return code;
    }
}
