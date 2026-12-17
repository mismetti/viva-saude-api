package br.vivamais.saude.shared.api;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

/**
 * Envelope padrão de todas as respostas da API.
 * <pre>
 * sucesso: { "success": true,  "data": {...},  "timestamp": "..." }
 * erro:    { "success": false, "error": {...}, "timestamp": "..." }
 * </pre>
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Envelope padrão das respostas")
public record ApiResponse<T>(boolean success, T data, ApiError error, Instant timestamp) {

    public static <T> ApiResponse<T> ok(T data) {
        return new ApiResponse<>(true, data, null, Instant.now());
    }

    public static ApiResponse<Void> fail(ApiError error) {
        return failure(error);
    }

    /** Erro com o tipo de dado do endpoint (útil quando o controller monta a resposta de erro). */
    public static <T> ApiResponse<T> failure(ApiError error) {
        return new ApiResponse<>(false, null, error, Instant.now());
    }
}
