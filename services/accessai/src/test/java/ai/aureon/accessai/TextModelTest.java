package ai.aureon.accessai;

import static org.junit.jupiter.api.Assertions.*;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class TextModelTest {
    @Test
    void acceptsALocalizedModelResponseAndKeepsTheReviewedFallbackForUnsafeOutput() throws IOException {
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        var output = new AtomicReference<>("अधिकृत संपर्काद्वारे नोकरीची खात्री करा.");
        var request = new AtomicReference<String>();
        server.createContext("/v1/chat/completions", exchange -> {
            try (exchange) {
                request.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                byte[] response = ("{\"choices\":[{\"message\":{\"content\":\"" + output.get() + "\"}}]}").getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, response.length);
                exchange.getResponseBody().write(response);
            }
        });
        server.start();
        try {
            var service = new LanguageController(new TextModel("http://127.0.0.1:" + server.getAddress().getPort() + "/v1",
                    "synthetic-test-model", ""));
            var input = new LanguageController.TransformInput(
                    "Pause before paying. Confirm the job offer through an official contact and keep the original message.",
                    "en", "mr", null);
            assertEquals("model", service.transform(input).mode());
            assertTrue(request.get().contains("synthetic-test-model"));
            assertTrue(request.get().contains("Confirm the job offer"));
            output.set("मराठी https://example.test/");
            var fallback = service.transform(input);
            assertEquals("reviewed", fallback.mode());
            assertTrue(fallback.text().contains("अधिकृत"));
            request.set(null);
            assertEquals("mr", service.detect(new LanguageController.DetectionInput("मला नोकरीसाठी पैसे मागितले.")).get("detectedLanguage"));
            assertNull(request.get(), "Language detection must not send the input to the model");
        } finally {
            server.stop(0);
        }
    }
}
