package ai.aureon.core.workspace;

import static ai.aureon.core.workspace.WorkspaceValues.*;

import ai.aureon.core.documents.PaperClient;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.client.RestClientResponseException;

@Component
class WorkflowRunner {
    private static final org.slf4j.Logger LOG = LoggerFactory.getLogger(WorkflowRunner.class);
    private static final Set<String> LANGUAGES = Set.of("en", "hi", "mr");
    private static final Pattern EMPLOYMENT = Pattern.compile(
            "\\b(?:job offer|employment offer|offer of employment|recruiters?|appointment letter|joining letter)\\b|नोकरी|नौकरी"
                    + "|\\b(?:employer|hiring)\\b.{0,80}\\bappointment terms\\b");
    private static final Pattern REFUND = Pattern.compile(
            "\\b(?:refunds?|reimbursements?|money back|revers(?:e|ed|ing) (?:the|my) charge)\\b|परतावा|धनवापसी");
    private static final Pattern SUSPICIOUS = Pattern.compile(
            "\\b(?:scams?|fraud|phishing|otp)\\b|https?://|फसवणूक|धोखाधड़ी"
                    + "|\\b(?:asks?|asked|request(?:s|ed)?|told)\\b.{0,55}\\b(?:pin|password|gift cards?|identity number)\\b"
                    + "|\\bgift cards?\\b.{0,50}\\b(?:prize|claim)\\b");
    private static final Pattern RENTAL = Pattern.compile(
            "\\b(?:rental|tenants?|tenancy|leases?|rent agreement|monthly rent|flat agreement)\\b|भाडे|किराया");
    private final WorkspaceStore store;
    private final WorkspaceJson json;
    private final DomainClients domain;
    private final PaperClient paper;

    WorkflowRunner(WorkspaceStore store, WorkspaceJson json, DomainClients domain, PaperClient paper) {
        this.store = store;
        this.json = json;
        this.domain = domain;
        this.paper = paper;
    }

    @Scheduled(fixedDelay = 500)
    void process() {
        var job = store.claim();
        if (job == null) return;
        var execution = new Execution(job);
        try {
            execution.run();
        } catch (LostJob ignored) {
            // A deletion or another lease owner made this execution obsolete.
        } catch (RuntimeException error) {
            LOG.warn("Workflow processing ended unexpectedly ({})", error.getClass().getSimpleName());
            store.complete(job, "failed", null, execution.progress());
        }
    }

    private final class Execution {
        private final WorkspaceStore.Job job;
        private final List<Map<String, Object>> steps;
        private final Map<String, Object> outputs;

        Execution(WorkspaceStore.Job job) {
            this.job = job;
            this.steps = new ArrayList<>(objects(job.progress().get("steps")));
            this.outputs = new LinkedHashMap<>(object(job.progress().get("outputs")));
        }

        void run() {
            String message = text(job.input());
            var detection = message.isBlank() ? Map.<String, Object>of()
                    : step("detect", "accessai", "detect_language", () -> json.read(domain.detect(message)));
            var documents = new ArrayList<Map<String, Object>>();
            for (UUID id : job.documentIds()) {
                var report = step("document-" + id, "paperpilot", "analyze_document", () -> {
                    var file = store.file(job.owner(), id);
                    return paper(id, file.contents(), file.mediaType(), null);
                });
                if (!report.isEmpty()) documents.add(report);
            }
            if (job.documentIds().isEmpty() && !message.isBlank() && !isLinkOnly(message)) {
                var report = step("text", "paperpilot", "analyze_text", () -> paper(job.id(), null, null, message));
                if (!report.isEmpty()) documents.add(report);
            }
            if (message.isBlank()) {
                String documentText = documents.stream().map(item -> text(item.get("summary"))).filter(line -> !line.isBlank())
                        .findFirst().orElse("");
                if (!documentText.isBlank()) detection = step("detect", "accessai", "detect_language", () -> json.read(domain.detect(documentText)));
            }

            List<Map<String, Object>> findings = documents.stream().flatMap(item -> objects(item.get("findings")).stream()).toList();
            Intent intent = intent(message, findings);
            Map<String, Object> fraud = Map.of();
            if (intent == Intent.OFFER || intent == Intent.FRAUD) {
                var observations = findings.stream().filter(finding -> finding.containsKey("evidence")).limit(20)
                        .map(finding -> Map.of("observation", finding.get("value"), "reference", finding.get("evidence"))).toList();
                if (!message.isBlank() || !observations.isEmpty()) {
                    var request = new LinkedHashMap<String, Object>();
                    if (!message.isBlank()) request.put("text", message);
                    if (!observations.isEmpty()) request.put("evidence", observations);
                    fraud = step("fraud", "scamshield", "assess_risk", () -> json.read(domain.analyzeScam(request)));
                } else skip("fraud", "scamshield", "assess_risk");
            }
            Map<String, Object> resolution = Map.of();
            if (intent == Intent.OFFER || intent == Intent.FRAUD || intent == Intent.REFUND) {
                var evidence = findings.stream().map(finding -> object(finding.get("evidence"))).filter(item -> !item.isEmpty()).limit(20).toList();
                resolution = step("resolution", "lifebridge", "plan_resolution", () -> json.read(domain.plan(Map.of(
                        "topic", intent == Intent.REFUND ? "consumer_refund" : "suspected_fraud", "jurisdiction", "IN",
                        "summary", intent == Intent.OFFER ? "employment_offer" : intent.name().toLowerCase(Locale.ROOT),
                        "evidence", evidence))));
            }

            var limitations = new ArrayList<String>();
            boolean hasDocuments = documents.stream().anyMatch(doc -> !text(doc.get("status")).equals("insufficient_text"));
            if (job.language() == null && !detection.isEmpty() && !LANGUAGES.contains(text(detection.get("detectedLanguage")))) {
                limitations.add("The input language was unclear. Select an output language to override English.");
            }
            if (documents.stream().anyMatch(doc -> !"complete".equals(doc.get("status")))) {
                limitations.add("Some document evidence could not be fully extracted.");
            }
            if (!hasDocuments && fraud.isEmpty() && resolution.isEmpty()) {
                store.complete(job, "failed", null, progress());
                return;
            }
            String detected = text(detection.get("detectedLanguage"));
            String preferred = job.language() != null ? job.language() : LANGUAGES.contains(detected) ? detected : "en";
            var localized = step("summary", "accessai", "simplify_guidance",
                    () -> json.read(domain.simplify(intent.guidance, preferred)));
            String language = preferred.equals(text(localized.get("language"))) && !text(localized.get("text")).isBlank() ? preferred : "en";
            if (!language.equals(preferred)) limitations.add("The requested language was unavailable. The overview is shown in English.");
            if (!language.equals("en")) limitations.add("The overview is localized. Source excerpts and official instructions retain their original text.");
            boolean missingCapability = steps.stream().anyMatch(item -> Set.of("failed", "skipped").contains(item.get("status")));
            if (missingCapability) limitations.add("One or more capabilities were unavailable. Review the workflow history.");
            var result = new LinkedHashMap<String, Object>();
            result.put("language", language);
            result.put("summary", localized.isEmpty() || !language.equals(preferred) ? intent.guidance : localized.get("text"));
            result.put("summaryMode", localized.isEmpty() ? "reviewed" : localized.getOrDefault("mode", "reviewed"));
            result.put("intent", intent.name().toLowerCase(Locale.ROOT));
            result.put("limitations", limitations);
            if (!documents.isEmpty()) result.put("documents", documents);
            if (!fraud.isEmpty()) result.put("fraud", fraud);
            if (!resolution.isEmpty()) result.put("resolution", resolution);
            store.complete(job, missingCapability || !language.equals(preferred)
                    || documents.stream().anyMatch(doc -> !"complete".equals(doc.get("status"))) ? "partial" : "succeeded",
                    result, progress());
        }

        private Map<String, Object> paper(UUID id, byte[] bytes, String type, String message) {
            var response = paper.analyze(id, bytes, type, message);
            if (!response.getStatusCode().is2xxSuccessful()) throw new ServiceFailure(response.getStatusCode().value());
            return json.read(response.getBody());
        }

        private Map<String, Object> step(String key, String service, String operation, Supplier<Map<String, Object>> call) {
            UUID id = UUID.nameUUIDFromBytes((job.id() + ":" + key).getBytes(StandardCharsets.UTF_8));
            var existing = steps.stream().filter(item -> id.toString().equals(String.valueOf(item.get("id")))).findFirst();
            if (existing.isPresent() && "succeeded".equals(existing.get().get("status"))) return object(outputs.get(key));
            if (existing.isPresent() && "failed".equals(existing.get().get("status"))) return Map.of();
            int attempts = existing.map(item -> ((Number) item.get("attempts")).intValue()).orElse(0);
            while (attempts < 2) {
                attempts++;
                replaceStep(id, service, operation, "running", attempts, null);
                try {
                    var output = call.get();
                    if (output.isEmpty()) throw new ServiceFailure(502);
                    outputs.put(key, output);
                    replaceStep(id, service, operation, "succeeded", attempts, null);
                    return output;
                } catch (LostJob error) {
                    throw error;
                } catch (RuntimeException error) {
                    int status = error instanceof ServiceFailure failure ? failure.status
                            : error instanceof RestClientResponseException response ? response.getStatusCode().value()
                            : error instanceof ErrorResponseException response ? response.getStatusCode().value() : 503;
                    if (attempts == 2 || status < 500 && status != 429) {
                        replaceStep(id, service, operation, "failed", attempts, status < 500 ? "input_unavailable" : "service_unavailable");
                        return Map.of();
                    }
                    try { Thread.sleep(300); }
                    catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                        throw new LostJob();
                    }
                }
            }
            replaceStep(id, service, operation, "failed", attempts, "interrupted");
            return Map.of();
        }

        private void skip(String key, String service, String operation) {
            UUID id = UUID.nameUUIDFromBytes((job.id() + ":" + key).getBytes(StandardCharsets.UTF_8));
            replaceStep(id, service, operation, "skipped", 0, "evidence_unavailable");
        }

        private void replaceStep(UUID id, String service, String operation, String status, int attempts, String failure) {
            var state = new LinkedHashMap<String, Object>();
            state.put("id", id.toString());
            state.put("service", service);
            state.put("operation", operation);
            state.put("status", status);
            state.put("attempts", attempts);
            if (failure != null) state.put("failureCode", failure);
            int index = 0;
            while (index < steps.size() && !id.toString().equals(String.valueOf(steps.get(index).get("id")))) index++;
            if (index == steps.size()) steps.add(state);
            else steps.set(index, state);
            if (!store.checkpoint(job, progress())) throw new LostJob();
        }

        private Map<String, Object> progress() {
            return Map.of("steps", steps, "outputs", outputs);
        }
    }

    private static boolean isLinkOnly(String text) {
        return text.matches("(?i)https?://\\S+");
    }

    private static Intent intent(String message, List<Map<String, Object>> findings) {
        String text = message.toLowerCase(Locale.ROOT);
        Set<String> kinds = findings.stream().map(item -> text(item.get("kind"))).collect(java.util.stream.Collectors.toSet());
        if (EMPLOYMENT.matcher(text).find() || kinds.contains("employer") && kinds.contains("salary")) return Intent.OFFER;
        if (REFUND.matcher(text).find() || kinds.contains("refund_reason")) return Intent.REFUND;
        if (SUSPICIOUS.matcher(text).find()) return Intent.FRAUD;
        if (RENTAL.matcher(text).find() || kinds.contains("rent")) return Intent.RENT;
        return Intent.GENERAL;
    }

    private enum Intent {
        OFFER("Pause before paying. Confirm the job offer through an official contact and keep the original message."),
        REFUND("Review your payment evidence, fill in the draft, and verify the official grievance channel."),
        RENT("Review rent, deposit, notice, and termination terms against the original agreement."),
        FRAUD("Verify the sender independently before paying or sharing sensitive information."),
        GENERAL("Review the extracted evidence and verify important details against the original.");

        private final String guidance;
        Intent(String guidance) { this.guidance = guidance; }
    }

    private static final class ServiceFailure extends RuntimeException {
        private final int status;
        ServiceFailure(int status) { this.status = status; }
    }

    private static final class LostJob extends RuntimeException {}
}
