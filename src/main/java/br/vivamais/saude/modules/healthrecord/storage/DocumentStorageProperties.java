package br.vivamais.saude.modules.healthrecord.storage;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Onde ficam os arquivos dos documentos clínicos ({@code app.documents.*}). O banco guarda só os metadados.
 *
 * @param storage  {@code gcs} (bucket do Google Cloud Storage, padrão em produção) ou {@code local} (pasta no disco)
 * @param bucket   nome do bucket, obrigatório com {@code gcs}
 * @param localDir pasta usada com {@code local}
 */
@Validated
@ConfigurationProperties(prefix = "app.documents")
public record DocumentStorageProperties(@NotNull Kind storage, String bucket, @NotBlank String localDir) {

    public enum Kind { GCS, LOCAL }

    @AssertTrue(message = "Com DOCUMENTS_STORAGE=gcs, defina DOCUMENTS_BUCKET")
    public boolean isBucketDefinedForGcs() {
        return storage != Kind.GCS || (bucket != null && !bucket.isBlank());
    }
}
