package br.vivamais.saude.modules.healthrecord.controller;

import br.vivamais.saude.modules.healthrecord.dto.CategoryDetails.DocumentDetails;
import br.vivamais.saude.modules.healthrecord.dto.CategoryDetails.DocumentUploadDetails;
import br.vivamais.saude.modules.healthrecord.dto.HealthRecordDtos.CorrectionRequest;
import br.vivamais.saude.modules.healthrecord.dto.HealthRecordDtos.HealthRecordRequest;
import br.vivamais.saude.modules.healthrecord.dto.HealthRecordDtos.HealthRecordResponse;
import br.vivamais.saude.modules.healthrecord.dto.HealthRecordDtos.HistoryPage;
import br.vivamais.saude.modules.healthrecord.dto.HealthRecordDtos.RecordFilter;
import br.vivamais.saude.modules.healthrecord.entity.ClinicalDocument;
import br.vivamais.saude.modules.healthrecord.entity.DocumentType;
import br.vivamais.saude.modules.healthrecord.service.DocumentService;
import br.vivamais.saude.modules.healthrecord.service.DocumentService.DocumentFile;
import br.vivamais.saude.modules.patient.controller.PatientRef;
import br.vivamais.saude.shared.api.ApiResponse;
import br.vivamais.saude.shared.config.OpenApiConfig;
import br.vivamais.saude.shared.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/patients/{patient}/documents")
@Tag(name = "Prontuário: documentos", description = "Documentos clínicos. O arquivo só sai no download")
@SecurityRequirement(name = OpenApiConfig.BEARER)
public class DocumentController extends CategoryController<ClinicalDocument, DocumentDetails> {

    private final DocumentService service;

    public DocumentController(DocumentService service) {
        super(service);
        this.service = service;
    }

    @GetMapping
    @PreAuthorize(CAN_ACCESS)
    @Operation(summary = "Listar", description = "Do evento mais recente para o mais antigo. Só metadados.")
    public ApiResponse<HistoryPage<HealthRecordResponse<DocumentDetails>>> list(
            @AuthenticationPrincipal Jwt jwt, @PathVariable PatientRef patient,
            @Valid @ParameterObject RecordFilter filter,
            @RequestParam(required = false) DocumentType type,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        CurrentUser user = CurrentUser.from(jwt);
        return ApiResponse.ok(service.list(user, patient.resolve(user), filter, type, page, size));
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(CAN_ACCESS)
    @Operation(summary = "Enviar documento", description = """
            Partes: "metadata" (application/json) e "file" (PDF, JPEG ou PNG, até 10 MB). O tipo é conferido pelo conteúdo.""")
    public ApiResponse<HealthRecordResponse<DocumentDetails>> upload(
            @AuthenticationPrincipal Jwt jwt, @PathVariable PatientRef patient,
            @Valid @RequestPart("metadata") HealthRecordRequest<DocumentUploadDetails> metadata,
            @RequestPart("file") MultipartFile file) throws IOException {
        CurrentUser user = CurrentUser.from(jwt);
        return ApiResponse.ok(service.upload(user, patient.resolve(user), metadata, file.getOriginalFilename(), file.getBytes()));
    }

    @PutMapping("/{id}")
    @PreAuthorize(CAN_ACCESS)
    @Operation(summary = "Corrigir metadados", description = CORRECT + " O arquivo não muda.")
    public ApiResponse<HealthRecordResponse<DocumentDetails>> correct(
            @AuthenticationPrincipal Jwt jwt, @PathVariable PatientRef patient, @PathVariable UUID id,
            @Valid @RequestBody CorrectionRequest<DocumentUploadDetails> request) {
        CurrentUser user = CurrentUser.from(jwt);
        return ApiResponse.ok(service.correctMetadata(user, patient.resolve(user), id, request));
    }

    @GetMapping("/{id}/content")
    @PreAuthorize(CAN_ACCESS)
    @Operation(summary = "Baixar o arquivo", description = "Download por profissional aparece para o paciente no registro de acessos.")
    public ResponseEntity<byte[]> download(@AuthenticationPrincipal Jwt jwt, @PathVariable PatientRef patient, @PathVariable UUID id) {
        CurrentUser user = CurrentUser.from(jwt);
        DocumentFile file = service.download(user, patient.resolve(user), id);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(file.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(file.fileName(), StandardCharsets.UTF_8).build().toString())
                .body(file.content());
    }
}
