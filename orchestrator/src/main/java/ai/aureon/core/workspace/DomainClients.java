package ai.aureon.core.workspace;

import ai.aureon.core.identity.IdentityTokens;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
class DomainClients {
    private final IdentityTokens tokens;
    private final Map<String, RestClient> clients;

    DomainClients(IdentityTokens tokens, @Value("${aureon.services.scamshield}") String scam,
            @Value("${aureon.services.lifebridge}") String life, @Value("${aureon.services.accessai}") String access) {
        this.tokens = tokens;
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build());
        factory.setReadTimeout(Duration.ofSeconds(10));
        this.clients = Map.of("scamshield", client(factory, scam), "lifebridge", client(factory, life), "accessai", client(factory, access));
    }

    byte[] analyzeScam(Map<String, Object> payload) {
        return call("scamshield", "/internal/v1/scams/analyze", payload);
    }

    byte[] plan(Map<String, Object> payload) {
        return call("lifebridge", "/internal/v1/resolution/plan", payload);
    }

    byte[] detect(String text) {
        return call("accessai", "/internal/v1/language/detect", Map.of("text", text));
    }

    byte[] simplify(String text, String language) {
        return call("accessai", "/internal/v1/language/simplify",
                Map.of("text", text, "targetLanguage", language, "sourceLanguage", "en"));
    }

    private byte[] call(String service, String path, Map<String, Object> payload) {
        return clients.get(service).post().uri(path).headers(headers -> headers.setBearerAuth(tokens.workflowToken(service)))
                .contentType(MediaType.APPLICATION_JSON).body(payload).retrieve().body(byte[].class);
    }

    private static RestClient client(JdkClientHttpRequestFactory factory, String url) {
        return RestClient.builder().baseUrl(url).requestFactory(factory).build();
    }
}
