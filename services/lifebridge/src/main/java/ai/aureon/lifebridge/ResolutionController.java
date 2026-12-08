package ai.aureon.lifebridge;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
class ResolutionController {
    private static final String REVIEWED = "2026-12-08";
    private static final Source NCH = new Source("nch", "National Consumer Helpline",
            "https://consumerhelpline.gov.in/public/", "Department of Consumer Affairs", "IN", REVIEWED);
    private static final Source NCRP = new Source("ncrp", "National Cyber Crime Reporting Portal",
            "https://cybercrime.gov.in/", "Ministry of Home Affairs", "IN", REVIEWED);
    private static final Source NCS = new Source("ncs", "National Career Service",
            "https://ncs.gov.in/", "Ministry of Labour and Employment", "IN", REVIEWED);
    private static final Set<String> TOPICS = Set.of("consumer_refund", "consumer_complaint", "suspected_fraud");

    @PostMapping("/internal/v1/resolution/plan")
    Map<String, Object> plan(@RequestBody Input input) {
        if (input.topic() == null || !TOPICS.contains(input.topic()) || input.summary() == null || input.summary().isBlank()
                || input.summary().length() > 8000 || input.evidence() != null && input.evidence().size() > 20) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Supply a supported topic and a short summary.");
        }
        if (!"IN".equals(input.jurisdiction())) {
            return Map.of("status", "no_verified_guidance", "steps", List.of(), "sources", List.of(),
                    "limitations", List.of("Verified guidance is currently available for India."));
        }
        return input.topic().equals("suspected_fraud") ? fraud(input.summary()) : consumer(input.topic());
    }

    private static Map<String, Object> consumer(String topic) {
        boolean refund = topic.equals("consumer_refund");
        var result = plan(List.of(
                step("collect", "Collect your records", "Keep the invoice, payment confirmation, and the seller’s written response.", NCH),
                step("review", "Review the draft", "Fill in the order reference, amount, dates, and outcome you are requesting before sending.", NCH),
                step("escalate", "Check the official grievance channel", "If the issue remains unresolved, use the National Consumer Helpline for guidance or grievance registration.", NCH)
        ), List.of(NCH));
        result.put("draft", Map.of("subject", refund ? "Request to review refund decision" : "Request to resolve order complaint",
                "body", "Hello,\n\nPlease review my concern about order [order reference] dated [date]. The amount is [amount]. I contacted support on [date], and the response was [response]. Please confirm the reason for the decision and the next steps for [requested outcome].\n\nI can share the invoice and relevant correspondence.\n\nThank you,\n[your name]",
                "sourceIds", List.of(NCH.id())));
        return result;
    }

    private static Map<String, Object> fraud(String summary) {
        boolean employment = summary.equals("employment_offer");
        return plan(List.of(
                step("verify_sender", "Verify the sender", "Find an independent official contact and confirm the request through that channel.",
                        employment ? NCS : NCRP),
                step("keep_evidence", "Keep evidence", "Save the original message and payment records if available.", NCRP),
                step("report", "Check official reporting options", "Use the National Cyber Crime Reporting Portal if you believe cybercrime occurred.", NCRP)
        ), employment ? List.of(NCS, NCRP) : List.of(NCRP));
    }

    private static LinkedHashMap<String, Object> plan(List<Step> steps, List<Source> sources) {
        var result = new LinkedHashMap<String, Object>();
        result.put("status", "ready");
        result.put("steps", steps);
        result.put("sources", sources);
        result.put("limitations", List.of("Verify the official information before acting. AUREON leaves submission and communication to you."));
        return result;
    }

    private static Step step(String key, String title, String instructions, Source source) {
        return new Step(UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8)), title, instructions, List.of(source.id()));
    }

    record Input(String topic, String jurisdiction, String summary, List<Map<String, Object>> evidence) {}
    record Source(String id, String title, String url, String publisher, String jurisdiction, String reviewedOn) {}
    record Step(UUID id, String title, String instructions, List<String> sourceIds) {}
}
