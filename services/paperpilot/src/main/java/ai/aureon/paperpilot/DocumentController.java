package ai.aureon.paperpilot;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Semaphore;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
class DocumentController {
    private final Semaphore slots = new Semaphore(1);
    private final DocumentText documents;

    DocumentController(DocumentText documents) {
        this.documents = documents;
    }

    @PostMapping(value = "/internal/v1/documents/inspect", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    Map<String, String> inspect(@RequestParam("file") MultipartFile file,
            @RequestParam(name = "mediaType", required = false) String mediaType) throws IOException {
        if (file.isEmpty()) {
            throw new DocumentProblem(HttpStatus.BAD_REQUEST, "empty_file", "Choose a nonempty file.");
        }
        if (!slots.tryAcquire()) {
            throw new DocumentProblem(HttpStatus.TOO_MANY_REQUESTS, "paperpilot_busy", "PaperPilot is busy. Try again shortly.");
        }
        try {
            return Map.of("mediaType", documents.inspect(file.getBytes(), mediaType));
        } finally {
            slots.release();
        }
    }

    @PostMapping(value = "/internal/v1/documents/analyze", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    DocumentFindings.Analysis analyze(@RequestParam("documentId") UUID id,
            @RequestParam(name = "file", required = false) MultipartFile file,
            @RequestParam(name = "mediaType", required = false) String mediaType,
            @RequestParam(name = "text", required = false) String text) throws IOException {
        if ((file == null) == (text == null) || file != null && file.isEmpty()
                || text != null && (text.isBlank() || text.codePointCount(0, text.length()) > 20_000)) {
            throw new DocumentProblem(HttpStatus.BAD_REQUEST, "invalid_document_input",
                    "Supply one nonempty file or up to 20,000 characters of text.");
        }
        if (!slots.tryAcquire()) {
            throw new DocumentProblem(HttpStatus.TOO_MANY_REQUESTS, "paperpilot_busy",
                    "PaperPilot is processing another document. Try again shortly.");
        }
        try {
            var extraction = file == null
                    ? new DocumentText.Extraction(List.of(new DocumentText.Page(1, text, false)), List.of())
                    : documents.read(file.getBytes(), mediaType);
            return DocumentFindings.analyze(id, extraction);
        } finally {
            slots.release();
        }
    }
}
