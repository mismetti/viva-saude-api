package br.vivamais.saude.modules.healthrecord.storage;

import com.google.cloud.storage.StorageOptions;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.nio.file.Path;

@Configuration
class DocumentStorageConfig {

    private static final Logger log = LoggerFactory.getLogger(DocumentStorageConfig.class);

    @Bean
    DocumentStorage documentStorage(DocumentStorageProperties props) {
        return switch (props.storage()) {
            case GCS -> {
                log.info("Documentos no bucket gs://{}", props.bucket());
                yield new GcsDocumentStorage(StorageOptions.getDefaultInstance().getService(), props.bucket());
            }
            case LOCAL -> {
                Path dir = Path.of(props.localDir()).toAbsolutePath().normalize();
                log.info("Documentos na pasta local {}", dir);
                yield new LocalDocumentStorage(dir);
            }
        };
    }
}
