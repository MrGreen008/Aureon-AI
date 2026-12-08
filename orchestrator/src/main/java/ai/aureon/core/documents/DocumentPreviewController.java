package ai.aureon.core.documents;

import ai.aureon.core.identity.IdentityTokens;
import java.io.IOException;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.multipart.MultipartFile;

@RestController
class DocumentPreviewController {
    private static final Set<Integer> DOCUMENT_ERRORS = Set.of(400, 413, 415, 422, 429, 503);
    private final IdentityTokens tokens;
    private final RestClient paperPilot;

    DocumentPreviewController(IdentityTokens tokens, @Value("${aureon.paperpilot.url}") String paperPilotUrl) {
        this.tokens = tokens;
        var client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
        var requestFactory = new JdkClientHttpRequestFactory(client);
        requestFactory.setReadTimeout(Duration.ofSeconds(55));
        this.paperPilot = RestClient.builder().baseUrl(paperPilotUrl).requestFactory(requestFactory).build();
    }

    @PostMapping(value = "/api/v1/document-previews", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    ResponseEntity<byte[]> preview(@RequestParam(name = "file", required = false) MultipartFile file,
            @RequestParam(name = "text", required = false) String text) throws IOException {
        var form = new LinkedMultiValueMap<String, Object>();
        form.add("documentId", UUID.randomUUID().toString());
        if (file != null) {
            var headers = new HttpHeaders();
            headers.setContentDisposition(ContentDisposition.formData().name("file").filename("document").build());
            headers.setContentType(MediaType.APPLICATION_OCTET_STREAM);
            form.add("file", new HttpEntity<>(file.getBytes(), headers));
            form.add("mediaType", file.getContentType() == null ? "application/octet-stream" : file.getContentType());
        }
        if (text != null) {
            var headers = new HttpHeaders();
            headers.setContentType(new MediaType("text", "plain", StandardCharsets.UTF_8));
            form.add("text", new HttpEntity<>(text, headers));
        }

        try {
            return paperPilot.post().uri("/internal/v1/documents/analyze")
                    .headers(headers -> headers.setBearerAuth(tokens.paperPilotToken()))
                    .contentType(MediaType.MULTIPART_FORM_DATA).body(form)
                    .exchange((request, response) -> {
                        int status = response.getStatusCode().value();
                        if (status != 200 && !DOCUMENT_ERRORS.contains(status)) {
                            throw unavailable();
                        }
                        return ResponseEntity.status(status).cacheControl(CacheControl.noStore())
                                .contentType(status == 200 ? MediaType.APPLICATION_JSON : MediaType.APPLICATION_PROBLEM_JSON)
                                .body(response.getBody().readAllBytes());
                    });
        } catch (RestClientException e) {
            throw unavailable();
        }
    }

    private static ErrorResponseException unavailable() {
        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE,
                "PaperPilot could not complete the preview. Try again shortly.");
        problem.setProperty("code", "paperpilot_unavailable");
        return new ErrorResponseException(HttpStatus.SERVICE_UNAVAILABLE, problem, null);
    }
}
