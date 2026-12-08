package ai.aureon.core.workspace;

import static ai.aureon.core.workspace.WorkspaceValues.*;

import ai.aureon.core.documents.PaperClient;
import java.io.IOException;
import java.net.URI;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1")
class WorkspaceController {
    private static final Set<String> LANGUAGES = Set.of("en", "hi", "mr");
    private static final Set<String> CASE_STATES = Set.of("open", "in_progress", "resolved");
    private static final Set<String> MEDIA = Set.of("application/pdf", "image/png", "image/jpeg");
    private final WorkspaceStore store;
    private final PaperClient paper;
    private final WorkspaceJson json;

    WorkspaceController(WorkspaceStore store, PaperClient paper, WorkspaceJson json) {
        this.store = store;
        this.paper = paper;
        this.json = json;
    }

    @PostMapping(value = "/documents", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    ResponseEntity<?> upload(@AuthenticationPrincipal Jwt token, @RequestParam("file") MultipartFile file) throws IOException {
        if (file.isEmpty()) throw invalid("Choose a nonempty PDF, PNG, or JPEG.");
        if (file.getSize() > 10L * 1024 * 1024) {
            throw problem(HttpStatus.CONTENT_TOO_LARGE, "file_limit", "Choose a file up to 10 MiB.");
        }
        byte[] contents = file.getBytes();
        var inspected = paper.inspect(contents, file.getContentType());
        if (!inspected.getStatusCode().is2xxSuccessful()) return inspected;
        String type = text(json.read(inspected.getBody()).get("mediaType"));
        if (!MEDIA.contains(type)) throw problem(HttpStatus.BAD_GATEWAY, "invalid_document_response", "The file type could not be verified.");
        String original = file.getOriginalFilename();
        String name = original == null ? "" : original.replace('\\', '/').replaceFirst(".*/", "")
                .replaceAll("\\p{C}", "").strip();
        if (name.isEmpty()) name = "Document";
        if (name.length() > 180) name = name.substring(0, name.offsetByCodePoints(0, Math.min(90, name.codePointCount(0, name.length()))));
        var result = store.upload(owner(token), name, type, contents);
        return ResponseEntity.created(URI.create("/api/v1/documents/" + result.get("id"))).body(result);
    }

    @GetMapping("/documents/{id}")
    Map<String, Object> document(@AuthenticationPrincipal Jwt token, @PathVariable UUID id) {
        return store.document(owner(token), id);
    }

    @GetMapping("/documents")
    Map<String, Object> documents(@AuthenticationPrincipal Jwt token) {
        return Map.of("items", store.evidence(owner(token)));
    }

    @DeleteMapping("/documents/{id}")
    ResponseEntity<Void> deleteDocument(@AuthenticationPrincipal Jwt token, @PathVariable UUID id) {
        store.deleteDocument(owner(token), id);
        return ResponseEntity.accepted().build();
    }

    @PostMapping("/requests")
    ResponseEntity<Map<String, UUID>> submit(@AuthenticationPrincipal Jwt token,
            @RequestHeader("Idempotency-Key") String key, @RequestBody WorkflowInput input) {
        var docs = documents(input.documentIds(), 3);
        String message = input.text() == null ? null : input.text().strip();
        if (message != null && (message.isEmpty() || message.length() > 20_000)
                || message == null && docs.isEmpty()) throw invalid("Add a description or up to three evidence files.");
        if (input.preferredLanguage() != null && !LANGUAGES.contains(input.preferredLanguage())) {
            throw invalid("Select English, Hindi, or Marathi.");
        }
        UUID id = store.queue(owner(token), key(key), message, docs, input.preferredLanguage(), input.caseId());
        return ResponseEntity.accepted().location(URI.create("/api/v1/requests/" + id))
                .header("Retry-After", "1").body(Map.of("id", id));
    }

    @GetMapping("/requests/{id}")
    Map<String, Object> request(@AuthenticationPrincipal Jwt token, @PathVariable UUID id) {
        return store.workflow(owner(token), id);
    }

    @GetMapping("/requests")
    Map<String, Object> requests(@AuthenticationPrincipal Jwt token, @RequestParam(required = false) UUID caseId,
            @RequestParam(required = false) String cursor, @RequestParam(defaultValue = "20") int limit) {
        return store.workflows(owner(token), caseId, cursor, limit(limit));
    }

    @PostMapping("/cases")
    ResponseEntity<Map<String, Object>> createCase(@AuthenticationPrincipal Jwt token,
            @RequestHeader("Idempotency-Key") String key, @RequestBody CaseInput input) {
        var result = store.createCase(owner(token), key(key), title(input.title()),
                input.documentIds() == null ? null : documents(input.documentIds(), 20), input.sourceRequestId());
        return ResponseEntity.created(URI.create("/api/v1/cases/" + result.get("id"))).body(result);
    }

    @GetMapping("/cases")
    Map<String, Object> cases(@AuthenticationPrincipal Jwt token, @RequestParam(required = false) String cursor,
            @RequestParam(defaultValue = "20") int limit) {
        return store.cases(owner(token), cursor, limit(limit));
    }

    @GetMapping("/cases/{id}")
    Map<String, Object> caseById(@AuthenticationPrincipal Jwt token, @PathVariable UUID id) {
        return store.caseById(owner(token), id);
    }

    @PatchMapping("/cases/{id}")
    Map<String, Object> patch(@AuthenticationPrincipal Jwt token, @PathVariable UUID id, @RequestBody CasePatch patch) {
        if (patch.revision() < 1 || patch.title() == null && patch.status() == null && patch.documentIds() == null && patch.action() == null) {
            throw invalid("Provide the current revision and a case change.");
        }
        if (patch.status() != null && !CASE_STATES.contains(patch.status())) throw invalid("Select a supported case status.");
        if (patch.action() != null && (patch.action().id() == null || patch.action().completed() == null)) {
            throw invalid("Provide the action ID and its completion state.");
        }
        return store.updateCase(owner(token), id, patch.revision(), patch.title() == null ? null : title(patch.title()),
                patch.status(), patch.documentIds() == null ? null : documents(patch.documentIds(), 20),
                patch.action() == null ? null : patch.action().id(), patch.action() == null ? null : patch.action().completed());
    }

    @DeleteMapping("/cases/{id}")
    ResponseEntity<Void> deleteCase(@AuthenticationPrincipal Jwt token, @PathVariable UUID id) {
        store.deleteCase(owner(token), id);
        return ResponseEntity.accepted().build();
    }

    private static UUID owner(Jwt token) {
        return UUID.fromString(token.getSubject());
    }

    private static String title(String title) {
        if (title == null || title.isBlank() || title.strip().length() > 160) throw invalid("Choose a title up to 160 characters.");
        return title.strip();
    }

    private static String key(String key) {
        if (key.isBlank() || key.length() > 128) throw invalid("Provide a valid idempotency key.");
        return key;
    }

    private static int limit(int limit) {
        if (limit < 1 || limit > 50) throw invalid("Choose a page size from 1 to 50.");
        return limit;
    }

    private static List<UUID> documents(List<UUID> values, int maximum) {
        if (values == null) return List.of();
        if (values.size() > maximum || values.stream().anyMatch(java.util.Objects::isNull)
                || new HashSet<>(values).size() != values.size()) throw invalid("Provide distinct, owned evidence IDs within the allowed limit.");
        return values;
    }

    record WorkflowInput(String text, List<UUID> documentIds, String preferredLanguage, UUID caseId) {}
    record CaseInput(String title, List<UUID> documentIds, UUID sourceRequestId) {}
    record CasePatch(int revision, String title, String status, List<UUID> documentIds, Action action) {}
    record Action(UUID id, Boolean completed) {}
}
