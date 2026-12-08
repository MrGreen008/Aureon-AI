package ai.aureon.accessai;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
class LanguageController {
    private static final Map<String, List<String>> TRANSLATIONS = Map.of(
            "Pause before paying. Confirm the job offer through an official contact and keep the original message.",
            List.of("भुगतान से पहले रुकें। आधिकारिक संपर्क से नौकरी के प्रस्ताव की पुष्टि करें और मूल संदेश संभालकर रखें।",
                    "पैसे देण्यापूर्वी थांबा. अधिकृत संपर्काद्वारे नोकरीच्या ऑफरची खात्री करा आणि मूळ संदेश जतन करा."),
            "Review your payment evidence, fill in the draft, and verify the official grievance channel.",
            List.of("भुगतान का प्रमाण देखें, मसौदा पूरा करें और आधिकारिक शिकायत माध्यम की पुष्टि करें।",
                    "पैसे भरल्याचा पुरावा पाहा, मसुदा पूर्ण करा आणि अधिकृत तक्रार माध्यमाची खात्री करा."),
            "Review rent, deposit, notice, and termination terms against the original agreement.",
            List.of("मूल समझौते में किराया, जमा राशि, सूचना अवधि और समाप्ति की शर्तें जाँचें।",
                    "मूळ करारातील भाडे, अनामत रक्कम, नोटीस आणि करार संपवण्याच्या अटी तपासा."),
            "Verify the sender independently before paying or sharing sensitive information.",
            List.of("भुगतान करने या संवेदनशील जानकारी देने से पहले प्रेषक की स्वतंत्र रूप से पुष्टि करें।",
                    "पैसे देण्यापूर्वी किंवा संवेदनशील माहिती देण्यापूर्वी पाठवणाऱ्याची स्वतंत्रपणे खात्री करा."),
            "Review the extracted evidence and verify important details against the original.",
            List.of("निकाले गए प्रमाण देखें और महत्वपूर्ण विवरण मूल दस्तावेज़ से जाँचें।",
                    "मिळालेले पुरावे पाहा आणि महत्त्वाचे तपशील मूळ दस्तऐवजातून तपासा.")
    );
    private static final Set<String> LANGUAGES = Set.of("en", "hi", "mr");
    private static final Pattern MARATHI = Pattern.compile("मला|माझ|आहे|आगाऊ|भाडे|नोकरी|पैसे मागितले|परतावा");
    private static final Pattern HINDI = Pattern.compile("मुझे|मेरा|मेरे|क्या|है|हैं|पहले भुगतान|किराया|नौकरी|धनवापसी");
    private final TextModel model;

    LanguageController(TextModel model) {
        this.model = model;
    }

    @PostMapping("/internal/v1/language/detect")
    Map<String, String> detect(@RequestBody DetectionInput request) {
        String text = input(request.text());
        long latin = text.codePoints().filter(cp -> Character.UnicodeScript.of(cp) == Character.UnicodeScript.LATIN
                && Character.isLetter(cp)).count();
        long devanagari = text.codePoints().filter(cp -> Character.UnicodeScript.of(cp) == Character.UnicodeScript.DEVANAGARI
                && Character.isLetter(cp)).count();
        if (latin >= 5 && devanagari >= 5) return detected("mixed", "medium");
        if (devanagari > 0) {
            boolean marathi = MARATHI.matcher(text).find();
            boolean hindi = HINDI.matcher(text).find();
            return marathi == hindi ? detected("und", "low") : detected(marathi ? "mr" : "hi", "medium");
        }
        return latin >= 3 ? detected("en", "medium") : detected("und", "low");
    }

    @PostMapping({"/internal/v1/language/translate", "/internal/v1/language/simplify"})
    Transformation transform(@RequestBody TransformInput request) {
        String text = input(request.text());
        String target = request.targetLanguage();
        List<String> values = request.protectedValues() == null ? List.of() : request.protectedValues();
        if (target == null || !LANGUAGES.contains(target) || values.size() > 20
                || values.stream().anyMatch(value -> value == null || value.isBlank() || !text.contains(value))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Provide a supported language and protected values found in the input.");
        }
        List<String> translations = TRANSLATIONS.get(text);
        if (translations != null && values.isEmpty()) {
            var generated = model.rephrase(text, target);
            if (generated.isPresent()) return new Transformation(generated.get(), target, List.of(), "model");
            return new Transformation(target.equals("en") ? text : translations.get(target.equals("hi") ? 0 : 1),
                    target, List.of(), "reviewed");
        }
        if (target.equals(request.sourceLanguage())) return new Transformation(text, target, List.of(), "unchanged");
        throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT, "A verified translation is unavailable for that text.");
    }

    private static String input(String text) {
        if (text == null || text.isBlank() || text.length() > 20_000) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Supply readable text up to 20,000 characters.");
        }
        return text.strip();
    }

    private static Map<String, String> detected(String language, String confidence) {
        return Map.of("detectedLanguage", language, "confidence", confidence);
    }

    record DetectionInput(String text) {}
    record TransformInput(String text, String sourceLanguage, String targetLanguage, List<String> protectedValues) {}
    record Transformation(String text, String language, List<String> limitations, String mode) {}
}
