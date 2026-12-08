package ai.aureon.accessai;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.databind.JsonNode;

@Component
class TextModel {
    private final RestClient client;
    private final String model;
    private final String token;

    TextModel(@Value("${aureon.model.url:}") String url, @Value("${aureon.model.name:}") String model,
            @Value("${aureon.model.token:}") String token) {
        this.model = model;
        this.token = token;
        var transport = new JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build());
        transport.setReadTimeout(Duration.ofSeconds(6));
        this.client = url.isBlank() || model.isBlank() ? null
                : RestClient.builder().baseUrl(url).requestFactory(transport).build();
    }

    Optional<String> rephrase(String reviewedText, String target) {
        if (client == null) return Optional.empty();
        try {
            var response = client.post().uri("/chat/completions")
                    .headers(headers -> { if (!token.isBlank()) headers.setBearerAuth(token); })
                    .body(Map.of("model", model, "max_completion_tokens", 180,
                            "messages", List.of(Map.of("role", "system", "content",
                                    "Rewrite the supplied safety guidance in plain language. Preserve the caution and intent. "
                                            + "Never add links, contact details, claims, or steps. Return one paragraph in language " + target + "."),
                                    Map.of("role", "user", "content", reviewedText))))
                    .retrieve().body(JsonNode.class);
            if (response == null) return Optional.empty();
            String text = response.path("choices").path(0).path("message").path("content").asString("").strip();
            boolean devanagari = text.codePoints().anyMatch(cp -> Character.UnicodeScript.of(cp) == Character.UnicodeScript.DEVANAGARI);
            boolean unsafe = text.isBlank() || text.length() > 600 || text.contains("\n")
                    || text.matches("(?is).*(?:https?[:/]|www\\.|[@<>]).*") || text.codePoints().anyMatch(Character::isDigit);
            return unsafe || target.equals("en") == devanagari ? Optional.empty() : Optional.of(text);
        } catch (RestClientException e) {
            return Optional.empty();
        }
    }
}
