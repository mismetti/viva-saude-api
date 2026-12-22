package br.vivamais.saude.modules.healthrecord.storage;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Até dez/2026 os arquivos ficavam no Postgres (tabela health_document_contents). Na subida, cada
 * arquivo que ainda estiver lá é copiado para o armazenamento atual, conferido pelo SHA-256 e só
 * então apagado do banco. Pode rodar em várias instâncias ao mesmo tempo e ser repetido sem efeito.
 * <p>Roda antes de o servidor web aceitar conexões: no Cloud Run a CPU só fica liberada durante a subida
 * e as requisições, e depois disso a cópia ficaria muito lenta.</p>
 */
@Component
public class LegacyDocumentMigration implements SmartInitializingSingleton {

    private static final Logger log = LoggerFactory.getLogger(LegacyDocumentMigration.class);

    private final JdbcTemplate jdbc;
    private final DocumentStorage storage;

    public LegacyDocumentMigration(JdbcTemplate jdbc, DocumentStorage storage) {
        this.jdbc = jdbc;
        this.storage = storage;
    }

    @Override
    public void afterSingletonsInstantiated() {
        migrate();
    }

    public void migrate() {
        Boolean exists = jdbc.queryForObject("SELECT to_regclass('health_document_contents') IS NOT NULL", Boolean.class);
        if (!Boolean.TRUE.equals(exists)) {
            return;
        }
        List<UUID> ids = jdbc.queryForList("SELECT document_id FROM health_document_contents", UUID.class);
        if (ids.isEmpty()) {
            return;
        }
        log.info("Movendo {} arquivo(s) de documento do banco para o armazenamento de documentos", ids.size());
        int moved = 0;
        for (UUID id : ids) {
            try {
                if (move(id)) {
                    moved++;
                }
            } catch (RuntimeException e) {
                // Fica no banco e é tentado de novo na próxima subida.
                log.error("Não foi possível mover o arquivo do documento {}", id, e);
            }
        }
        log.info("{} de {} arquivo(s) movido(s)", moved, ids.size());
    }

    private boolean move(UUID id) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT r.patient_id, d.content_type, d.sha256, c.content
                FROM health_document_contents c
                JOIN health_documents d ON d.id = c.document_id
                JOIN health_records r ON r.id = d.id
                WHERE c.document_id = ?""", id);
        if (rows.isEmpty()) {
            return false; // outra instância já moveu
        }
        Map<String, Object> row = rows.getFirst();
        byte[] content = (byte[]) row.get("content");
        String sha = (String) row.get("sha256");
        if (!sha.equals(sha256(content))) {
            log.error("Arquivo do documento {} não confere com o SHA-256 registrado; mantido no banco", id);
            return false;
        }
        String key = DocumentStorage.keyOf((UUID) row.get("patient_id"), id);
        if (storage.get(key).isEmpty()) {
            try {
                storage.put(key, content, (String) row.get("content_type"));
            } catch (RuntimeException e) {
                // Outra instância pode ter gravado no mesmo instante: vale o que estiver lá, se for idêntico.
                if (storage.get(key).isEmpty()) {
                    throw e;
                }
            }
        }
        Optional<byte[]> stored = storage.get(key);
        if (stored.isEmpty() || !Arrays.equals(stored.get(), content)) {
            log.error("Arquivo do documento {} no armazenamento difere do banco; mantido no banco", id);
            return false;
        }
        jdbc.update("DELETE FROM health_document_contents WHERE document_id = ?", id);
        return true;
    }

    static String sha256(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
