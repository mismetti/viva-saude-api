package br.vivamais.saude.modules.healthrecord.storage;

import com.google.cloud.storage.BlobId;
import com.google.cloud.storage.BlobInfo;
import com.google.cloud.storage.Storage;
import com.google.cloud.storage.StorageException;

import java.util.Optional;

/**
 * Arquivos num bucket privado do Google Cloud Storage. No Cloud Run a autenticação é a da conta de
 * serviço do serviço; ela só pode criar e ler objetos, nunca apagar ou sobrescrever.
 */
public class GcsDocumentStorage implements DocumentStorage {

    private final Storage storage;
    private final String bucket;

    public GcsDocumentStorage(Storage storage, String bucket) {
        this.storage = storage;
        this.bucket = bucket;
    }

    @Override
    public void put(String key, byte[] content, String contentType) {
        BlobInfo info = BlobInfo.newBuilder(BlobId.of(bucket, key)).setContentType(contentType).build();
        // doesNotExist: o Storage recusa a gravação se o objeto já existir (nada é sobrescrito).
        storage.create(info, content, Storage.BlobTargetOption.doesNotExist());
    }

    @Override
    public Optional<byte[]> get(String key) {
        try {
            return Optional.of(storage.readAllBytes(BlobId.of(bucket, key)));
        } catch (StorageException e) {
            if (e.getCode() == 404) {
                return Optional.empty();
            }
            throw e;
        }
    }
}
