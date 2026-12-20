package br.vivamais.saude.modules.healthrecord.storage;

import com.google.cloud.NoCredentials;
import com.google.cloud.storage.BucketInfo;
import com.google.cloud.storage.Storage;
import com.google.cloud.storage.StorageOptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.GenericContainer;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class DocumentStorageTest {

    private static final byte[] PDF = "%PDF-1.4 exame".getBytes(StandardCharsets.UTF_8);

    @Test
    void keyHasOnlyIdentifiers() {
        UUID patient = UUID.randomUUID();
        UUID document = UUID.randomUUID();
        assertThat(DocumentStorage.keyOf(patient, document)).isEqualTo("documents/" + patient + "/" + document);
    }

    /** Emulador do Cloud Storage num contêiner (pulado sem Docker). */
    @Test
    void bucketStoresReadsAndNeverOverwrites() {
        assumeTrue(DockerClientFactory.instance().isDockerAvailable(), "sem Docker");
        try (GenericContainer<?> gcs = new GenericContainer<>("fsouza/fake-gcs-server:1.52")
                .withExposedPorts(4443).withCommand("-scheme", "http", "-port", "4443")) {
            gcs.start();
            Storage fake = StorageOptions.newBuilder()
                    .setHost("http://" + gcs.getHost() + ":" + gcs.getMappedPort(4443))
                    .setProjectId("teste").setCredentials(NoCredentials.getInstance())
                    .build().getService();
            fake.create(BucketInfo.of("bucket-teste"));
            checkBucket(fake);
        }
    }

    private static void checkBucket(Storage fake) {
        GcsDocumentStorage storage = new GcsDocumentStorage(fake, "bucket-teste");
        String key = DocumentStorage.keyOf(UUID.randomUUID(), UUID.randomUUID());

        assertThat(storage.get(key)).isEmpty();
        storage.put(key, PDF, "application/pdf");
        assertThat(storage.get(key)).hasValueSatisfying(c -> assertThat(c).isEqualTo(PDF));
        assertThat(fake.get("bucket-teste", key).getContentType()).isEqualTo("application/pdf");
        assertThatThrownBy(() -> storage.put(key, "outro".getBytes(StandardCharsets.UTF_8), "application/pdf"))
                .isInstanceOf(RuntimeException.class);
        assertThat(storage.get(key)).hasValueSatisfying(c -> assertThat(c).isEqualTo(PDF));
    }

    @Test
    void localFolderStoresReadsAndNeverOverwrites(@TempDir Path dir) {
        LocalDocumentStorage storage = new LocalDocumentStorage(dir);
        String key = DocumentStorage.keyOf(UUID.randomUUID(), UUID.randomUUID());

        assertThat(storage.get(key)).isEmpty();
        storage.put(key, PDF, "application/pdf");
        assertThat(storage.get(key)).hasValueSatisfying(c -> assertThat(c).isEqualTo(PDF));
        assertThatThrownBy(() -> storage.put(key, "outro".getBytes(StandardCharsets.UTF_8), "application/pdf"))
                .isInstanceOf(RuntimeException.class);
    }

    @Test
    void localFolderNeverLeavesItsRoot(@TempDir Path dir) {
        LocalDocumentStorage storage = new LocalDocumentStorage(dir.resolve("docs"));
        assertThatThrownBy(() -> storage.put("../fora.pdf", PDF, "application/pdf")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> storage.get("../../etc/passwd")).isInstanceOf(IllegalArgumentException.class);
    }
}
