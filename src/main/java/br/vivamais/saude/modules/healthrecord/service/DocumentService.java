package br.vivamais.saude.modules.healthrecord.service;

import br.vivamais.saude.modules.healthrecord.dto.CategoryDetails.DocumentDetails;
import br.vivamais.saude.modules.healthrecord.dto.CategoryDetails.DocumentUploadDetails;
import br.vivamais.saude.modules.healthrecord.dto.HealthRecordDtos.CorrectionRequest;
import br.vivamais.saude.modules.healthrecord.dto.HealthRecordDtos.HealthRecordRequest;
import br.vivamais.saude.modules.healthrecord.dto.HealthRecordDtos.HealthRecordResponse;
import br.vivamais.saude.modules.healthrecord.dto.HealthRecordDtos.HistoryPage;
import br.vivamais.saude.modules.healthrecord.dto.HealthRecordDtos.RecordFilter;
import br.vivamais.saude.modules.healthrecord.entity.ClinicalDocument;
import br.vivamais.saude.modules.healthrecord.entity.DocumentType;
import br.vivamais.saude.modules.healthrecord.entity.RecordCategory;
import br.vivamais.saude.modules.healthrecord.entity.RecordInit;
import br.vivamais.saude.modules.healthrecord.mapper.RecordHeaderMapper;
import br.vivamais.saude.modules.healthrecord.repository.ClinicalDocumentRepository;
import br.vivamais.saude.modules.healthrecord.repository.RecordSpecs;
import br.vivamais.saude.modules.healthrecord.storage.DocumentStorage;
import br.vivamais.saude.modules.privacy.entity.AuditAction;
import br.vivamais.saude.shared.exception.Exceptions.BusinessRuleException;
import br.vivamais.saude.shared.exception.Exceptions.NotFoundException;
import br.vivamais.saude.shared.security.CurrentUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.UUID;

/**
 * Documentos clínicos. Listas e consulta individual devolvem só metadados; o arquivo sai apenas em {@link #download}.
 * O arquivo fica no {@link DocumentStorage} (bucket do Cloud Storage em produção), nunca no banco.
 */
@Service
public class DocumentService extends CategoryRecordService<ClinicalDocument, DocumentDetails> {

    public static final int MAX_BYTES = 10 * 1024 * 1024;
    private static final int MAX_NAME = 160;

    private static final Logger log = LoggerFactory.getLogger(DocumentService.class);

    private final DocumentStorage storage;

    public DocumentService(ClinicalDocumentRepository repository, DocumentStorage storage, RecordSupport support,
                           RecordHeaderMapper headers, RevisionHistory history) {
        super(RecordCategory.DOCUMENTO, repository, support, headers, history);
        this.storage = storage;
    }

    public record DocumentFile(String fileName, String contentType, byte[] content) {
    }

    public HistoryPage<HealthRecordResponse<DocumentDetails>> list(CurrentUser user, UUID patientId, RecordFilter filter,
                                                                  DocumentType type, int page, int size) {
        return search(user, patientId, filter, RecordSpecs.equal("type", type), page, size);
    }

    @Transactional
    public HealthRecordResponse<DocumentDetails> upload(CurrentUser user, UUID patientId,
                                                        HealthRecordRequest<DocumentUploadDetails> request,
                                                        String fileName, byte[] content) {
        support.requireAccess(user, patientId, AuditAction.HEALTH_RECORD_CREATED);
        if (content.length == 0 || content.length > MAX_BYTES) {
            throw new BusinessRuleException("INVALID_DOCUMENT", "O arquivo não pode estar vazio nem passar de 10 MB.");
        }
        RecordInit init = support.prepare(user, patientId, request.record());
        ClinicalDocument document = build(init, new DocumentDetails(request.details().type(), safeName(fileName),
                detectType(content), content.length, sha256(content)));
        HealthRecordResponse<DocumentDetails> response = save(user, document);
        // Por último, ainda dentro da transação: se o envio do arquivo falhar, o registro não é gravado.
        storage.put(DocumentStorage.keyOf(patientId, document.getId()), content, document.getContentType());
        return response;
    }

    /** Corrige os metadados. O arquivo é sempre o original: para trocá-lo, exclua o registro e envie outro. */
    @Transactional
    public HealthRecordResponse<DocumentDetails> correctMetadata(CurrentUser user, UUID patientId, UUID id,
                                                                 CorrectionRequest<DocumentUploadDetails> request) {
        support.requireAccess(user, patientId, AuditAction.HEALTH_RECORD_CORRECTED);
        ClinicalDocument d = load(patientId, id);
        return correct(user, d, request.version(), request.reason(), request.record(), new DocumentDetails(
                request.details().type(), d.getFileName(), d.getContentType(), d.getSizeBytes(), d.getSha256()));
    }

    public DocumentFile download(CurrentUser user, UUID patientId, UUID id) {
        support.requireAccess(user, patientId, AuditAction.READ_HEALTH_DOCUMENT);
        ClinicalDocument document = load(patientId, id);
        byte[] content = storage.get(DocumentStorage.keyOf(patientId, id)).orElseThrow(() -> new NotFoundException("Arquivo"));
        if (!document.getSha256().equals(sha256(content))) {
            // O arquivo guardado não é o que foi enviado: melhor não entregar do que entregar errado.
            log.error("Arquivo do documento {} não confere com o SHA-256 registrado", id);
            throw new IllegalStateException("Arquivo do documento " + id + " não confere com o SHA-256 registrado");
        }
        support.auditRead(user, patientId, AuditAction.READ_HEALTH_DOCUMENT, id.toString());
        return new DocumentFile(document.getFileName(), document.getContentType(), content);
    }

    @Override
    protected ClinicalDocument build(RecordInit init, DocumentDetails d) {
        return new ClinicalDocument(init, d.type(), d.fileName(), d.contentType(), d.sizeBytes(), d.sha256());
    }

    @Override
    protected DocumentDetails toDetails(ClinicalDocument r, boolean full) {
        return new DocumentDetails(r.getType(), r.getFileName(), r.getContentType(), r.getSizeBytes(), r.getSha256());
    }

    /** O tipo vem dos primeiros bytes do arquivo, não da extensão nem do que o cliente declara. */
    private static String detectType(byte[] c) {
        if (startsWith(c, '%', 'P', 'D', 'F', '-')) {
            return "application/pdf";
        }
        if (startsWith(c, 0xFF, 0xD8, 0xFF)) {
            return "image/jpeg";
        }
        if (startsWith(c, 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A)) {
            return "image/png";
        }
        throw new BusinessRuleException("INVALID_DOCUMENT", "Envie um arquivo PDF, JPEG ou PNG.");
    }

    private static boolean startsWith(byte[] content, int... prefix) {
        if (content.length < prefix.length) {
            return false;
        }
        for (int i = 0; i < prefix.length; i++) {
            if ((content[i] & 0xFF) != prefix[i]) {
                return false;
            }
        }
        return true;
    }

    /** Sem caminho nem caracteres de controle, limitado ao tamanho da coluna (mantém o fim, onde está a extensão). */
    private static String safeName(String raw) {
        String name = raw == null ? "" : raw.substring(Math.max(raw.lastIndexOf('/'), raw.lastIndexOf('\\')) + 1)
                .replaceAll("\\p{Cntrl}", "").trim();
        if (name.isEmpty()) {
            return "documento";
        }
        return name.length() <= MAX_NAME ? name : name.substring(name.length() - MAX_NAME);
    }

    private static String sha256(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
