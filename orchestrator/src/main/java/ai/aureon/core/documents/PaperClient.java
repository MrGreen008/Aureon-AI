package ai.aureon.core.documents;

import ai.aureon.core.identity.IdentityTokens;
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
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
public class PaperClient {
    private static final Set<Integer> DOCUMENT_ERRORS = Set.of(400, 413, 415, 422, 429, 503);
    private final IdentityTokens tokens;
    private final RestClient client;

    public PaperClient(IdentityTokens tokens, @Value("${aureon.paperpilot.url}") String url) {
        this.tokens = tokens;
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build());
        factory.setReadTimeout(Duration.ofSeconds(52));
        this.client = RestClient.builder().baseUrl(url).requestFactory(factory).build();
    }

    public ResponseEntity<byte[]> analyze(UUID id, byte[] file, String mediaType, String text) {
        return request("analyze", id, file, mediaType, text);
    }

    public ResponseEntity<byte[]> inspect(byte[] file, String mediaType) {
        return request("inspect", null, file, mediaType, null);
    }

    private ResponseEntity<byte[]> request(String operation, UUID id, byte[] file, String mediaType, String text) {
        var form = new LinkedMultiValueMap<String, Object>();
        if (id != null) form.add("documentId", id.toString());
        if (file != null) {
            var headers = new HttpHeaders();
            headers.setContentDisposition(ContentDisposition.formData().name("file").filename("document").build());
            headers.setContentType(MediaType.APPLICATION_OCTET_STREAM);
            form.add("file", new HttpEntity<>(file, headers));
            form.add("mediaType", mediaType == null ? "application/octet-stream" : mediaType);
        }
        if (text != null) {
            var headers = new HttpHeaders();
            headers.setContentType(new MediaType("text", "plain", StandardCharsets.UTF_8));
            form.add("text", new HttpEntity<>(text, headers));
        }
        try {
            return client.post().uri("/internal/v1/documents/" + operation)
                    .headers(headers -> headers.setBearerAuth(tokens.paperPilotToken()))
                    .contentType(MediaType.MULTIPART_FORM_DATA).body(form)
                    .exchange((request, response) -> {
                        int status = response.getStatusCode().value();
                        if (status != 200 && !DOCUMENT_ERRORS.contains(status)) throw unavailable();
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
                "PaperPilot could not complete the document check. Try again shortly.");
        problem.setProperty("code", "paperpilot_unavailable");
        return new ErrorResponseException(HttpStatus.SERVICE_UNAVAILABLE, problem, null);
    }
}
