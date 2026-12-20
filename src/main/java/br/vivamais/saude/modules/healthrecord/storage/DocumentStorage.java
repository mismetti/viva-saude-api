package br.vivamais.saude.modules.healthrecord.storage;

import java.util.Optional;
import java.util.UUID;

/**
 * Guarda e lê os arquivos dos documentos clínicos. Um arquivo é gravado uma única vez e nunca é
 * sobrescrito: a correção de um documento muda só os metadados, e a exclusão é lógica.
 */
public interface DocumentStorage {

    /** Caminho do arquivo. Só identificadores, nenhum dado pessoal no nome. */
    static String keyOf(UUID patientId, UUID documentId) {
        return "documents/" + patientId + "/" + documentId;
    }

    /** Grava o arquivo. Falha se já existir um arquivo com essa chave. */
    void put(String key, byte[] content, String contentType);

    /** Lê o arquivo, ou vazio se ele não existir. */
    Optional<byte[]> get(String key);
}
