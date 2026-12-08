package ai.aureon.scamshield;

import java.net.URI;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
class ScamController {
    private static final Pattern LINK = Pattern.compile("(?i)https?://[^\\s<>\"\\[\\]]{1,2048}");
    private static final Pattern EXPLICITLY_FREE = Pattern.compile(
            "(?i)\\b(?:no\\s+(?:upfront|advance|processing|registration)\\s+(?:fee|payment|charge)"
                    + "|(?:upfront\\s+(?:fee|payment)|(?:processing|registration)\\s+fee)\\s+"
                    + "(?:is\\s+|are\\s+)?(?:not required|waived))\\b");
    private static final Pattern CREDENTIAL_ADVICE = Pattern.compile(
            "(?iu)\\b(?:never|do not|don't)\\s+(?:share|send|enter|provide)\\s+(?:your\\s+)?"
                    + "(?:otp|password|pin|verification code)\\b");
    private static final List<Signal> SIGNALS = List.of(
            signal("upfront_payment", "\\b(upfront|advance fee|processing fee|registration fee|pay a fee|pay before)\\b|आगाऊ|पहले भुगतान"
                            + "|\\b(?:asks?|wants?|requests?|requires?|demands?)\\b.{0,40}\\bdeposit\\b.{0,40}\\b(?:interview|joining|appointment|job offer)\\b",
                    "The message or evidence requests an upfront payment.", 3),
            signal("credential_request", "\\b(share|send|enter|verify|provide)\\b.{0,45}\\b(otp|password|pin|verification code)\\b",
                    "The message requests a password, PIN, or one-time verification code.", 3),
            signal("identity_request", "\\b(asks?|asked|send|share|provide)\\b.{0,55}\\b(?:identity number|aadhaar number)\\b",
                    "The message may request sensitive identity information. Verify why it is needed through an independent channel.", 3),
            signal("time_pressure", "\\b(act now|urgent|immediately|within (?:\\d+|one) hours?)\\b|तात्काळ|तुरंत",
                    "Time pressure can discourage independent verification.", 1),
            signal("unusual_payment", "\\b(gift cards?|crypto(?:currency)?|personal account)\\b",
                    "The payment method makes independent verification or recovery more difficult.", 2)
    );

    @PostMapping("/internal/v1/scams/analyze")
    Map<String, Object> analyze(@RequestBody Input input) {
        String text = input.text() == null ? "" : input.text().strip();
        var evidence = input.evidence() == null ? List.<Observation>of() : input.evidence();
        var urls = input.urls() == null ? List.<String>of() : input.urls();
        if (text.length() > 20_000 || evidence.size() > 20 || urls.size() > 10
                || (text.isBlank() && evidence.isEmpty() && urls.isEmpty())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Supply text, evidence, or up to ten URLs.");
        }

        var hits = new LinkedHashMap<String, Hit>();
        for (var signal : SIGNALS) {
            for (var item : evidence) {
                if (item != null && item.observation() != null && matches(signal, item.observation())) {
                    hits.put(signal.code(), new Hit(signal.reason(), signal.weight(), item.reference()));
                    break;
                }
            }
            if (!hits.containsKey(signal.code()) && matches(signal, text)) {
                hits.put(signal.code(), new Hit(signal.reason(), signal.weight(), null));
            }
        }

        LINK.matcher(text).results().limit(10).map(match -> match.group()).forEach(url -> inspectUrl(url, hits));
        urls.forEach(url -> inspectUrl(url, hits));
        int score = hits.values().stream().mapToInt(Hit::weight).sum();
        String risk = score >= 3 ? "high" : score > 0 ? "elevated" : "indeterminate";
        var indicators = hits.entrySet().stream().map(entry -> {
            var indicator = new LinkedHashMap<String, Object>();
            indicator.put("code", entry.getKey());
            indicator.put("reason", entry.getValue().reason());
            if (entry.getValue().reference() != null) indicator.put("reference", entry.getValue().reference());
            return indicator;
        }).toList();
        var result = new LinkedHashMap<String, Object>();
        result.put("risk", risk);
        result.put("explanation", score == 0
                ? "The available evidence is insufficient to confirm whether this is genuine."
                : "The supplied material contains warning signs. Verify the sender independently before acting.");
        result.put("indicators", indicators);
        result.put("verificationSteps", List.of("Find contact details on the organization’s official website.",
                "Verify any payment or sensitive-data request through that independent channel."));
        result.put("limitations", List.of("This assessment uses the supplied material and URL structure. It cannot verify the sender or the destination."));
        if (score > 0) result.put("reportingTopic", "suspected_fraud");
        return result;
    }

    private static boolean matches(Signal signal, String text) {
        String content = switch (signal.code()) {
            case "credential_request" -> CREDENTIAL_ADVICE.matcher(text).replaceAll(" ");
            case "upfront_payment" -> EXPLICITLY_FREE.matcher(text).replaceAll(" ");
            default -> text;
        };
        return signal.pattern().matcher(content).find();
    }

    private static void inspectUrl(String value, Map<String, Hit> hits) {
        if (value == null || value.length() > 2048) return;
        try {
            var uri = URI.create(value.strip().replaceFirst("[.,;!?)}]+$", ""));
            String host = uri.getHost();
            if (host == null || !List.of("http", "https").contains(String.valueOf(uri.getScheme()).toLowerCase(Locale.ROOT))) {
                hits.putIfAbsent("unclear_destination", new Hit("The destination could not be verified from the supplied text.", 1, null));
                return;
            }
            if (uri.getUserInfo() != null || host.matches("[0-9.]+") || host.startsWith("[") || host.contains("xn--")) {
                hits.putIfAbsent("unusual_destination", new Hit("The displayed link has an unusual destination format that warrants verification.", 2, null));
            }
            if ("http".equalsIgnoreCase(uri.getScheme())) {
                hits.putIfAbsent("unencrypted_link", new Hit("The link uses HTTP, which does not protect information in transit.", 1, null));
            }
        } catch (IllegalArgumentException error) {
            hits.putIfAbsent("unclear_destination", new Hit("The link could not be parsed as a standard web address.", 1, null));
        }
    }

    private static Signal signal(String code, String pattern, String reason, int weight) {
        return new Signal(code, Pattern.compile(pattern, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE), reason, weight);
    }

    record Input(String text, List<String> urls, List<Observation> evidence) {}
    record Observation(String observation, Map<String, Object> reference) {}
    private record Signal(String code, Pattern pattern, String reason, int weight) {}
    private record Hit(String reason, int weight, Map<String, Object> reference) {}
}
