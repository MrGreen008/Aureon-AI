package ai.aureon.core.documents;

import java.io.IOException;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
class DocumentPreviewController {
    private final PaperClient paper;

    DocumentPreviewController(PaperClient paper) {
        this.paper = paper;
    }

    @PostMapping(value = "/api/v1/document-previews", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    ResponseEntity<byte[]> preview(@RequestParam(name = "file", required = false) MultipartFile file,
            @RequestParam(name = "text", required = false) String text) throws IOException {
        return paper.analyze(UUID.randomUUID(), file == null ? null : file.getBytes(),
                file == null ? null : file.getContentType(), text);
    }
}
