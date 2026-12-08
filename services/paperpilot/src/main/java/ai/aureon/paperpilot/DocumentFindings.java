package ai.aureon.paperpilot;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

final class DocumentFindings {
    private static final int LIMIT = 24;
    private static final List<Rule> RULES = List.of(
            rule("employer", "employer|company name|कंपनीचे नाव", "Confirm the employer through a contact you find independently."),
            rule("salary", "salary|compensation|वेतन|पगार", "Confirm the pay amount and whether it is monthly or annual."),
            rule("payment_clause", "upfront|advance fee|registration fee|payment required|processing fee|आगाऊ", "Verify any payment request independently before transferring money."),
            rule("deposit", "deposit|अनामत|जमा राशि", "Confirm when the deposit is refundable and what may be deducted."),
            rule("rent", "\\brent\\b|किराया|भाडे", "Confirm the rent, due date, and any additional charges."),
            rule("notice_period", "notice period|notice of|नोटीस", "Ask how and when to give notice."),
            rule("lock_in_period", "lock[ -]in|minimum term", "Check the consequences of ending the agreement during the lock-in period."),
            rule("termination_clause", "termination|terminate|early exit", "Review the conditions and costs for ending the agreement."),
            rule("refund_reason", "refund.{0,28}(refused|rejected|denied|declined)|(refused|rejected|denied|declined).{0,28}refund|परतावा|धनवापसी", "Keep a copy of the refund decision and the reason given."),
            rule("transaction_date", "\\b(?:invoice|transaction|purchase|order)?\\s*date\\b|दिनांक|तारीख", "Check the transaction date against your original record."),
            rule("transaction_amount", "\\b(total|amount paid|transaction amount|invoice amount)\\b|एकूण|कुल राशि", "Check the amount against the original payment record."),
            rule("obligation", "\\b(must|shall|required to|agrees to)\\b|अनिवार्य|बंधनकारक", "Confirm who is responsible for each obligation and when it is due.")
    );
    private static final List<Pattern> SENSITIVE = List.of(
            Pattern.compile("(?iu)[\\p{L}\\d._%+\\-]+@[\\p{L}\\d.\\-]+\\.[\\p{L}]{2,}"),
            Pattern.compile("(?iu)\\b(?:\\+?91[ -]?)?[6-9][0-9]{4}[ -]?[0-9]{5}\\b"),
            Pattern.compile("(?iu)\\b[A-Z]{5}\\d{4}[A-Z]\\b"),
            Pattern.compile("(?U)\\b\\d{4}[ -]\\d{4}[ -]\\d{4}\\b"),
            Pattern.compile("(?U)(?<!\\d)(?:\\d[ -]?){12,18}\\d(?!\\d)"),
            Pattern.compile("(?iu)((?:aadhaar|aadhar|bank account|account number|ifsc|otp)[ \\t]*(?:number|no\\.?|code)?[ \\t]*[:#-]?[ \\t]*)[\\p{L}\\d]+(?:[ -]+\\d+)*")
    );

    private DocumentFindings() {}

    static Analysis analyze(UUID id, DocumentText.Extraction extraction) {
        var findings = new ArrayList<Finding>();
        var checklist = new LinkedHashSet<String>();
        var summaryLines = new ArrayList<String>();
        var seen = new LinkedHashSet<String>();
        var limitations = new ArrayList<>(extraction.limitations());
        boolean emptyPage = false;
        boolean truncated = false;
        boolean scanned = false;
        for (var page : extraction.pages()) {
            if (!DocumentText.hasText(page.text())) {
                emptyPage = true;
                continue;
            }
            scanned |= page.scanned();
            for (String rawLine : redact(page.text()).lines().toList()) {
                String line = shorten(rawLine.strip(), 300);
                if (line.isBlank()) continue;
                if (summaryLines.size() < 3) summaryLines.add(line);
                for (var rule : RULES) {
                    if (!rule.pattern().matcher(line).find() || !seen.add(rule.kind() + "\n" + line)) continue;
                    if (findings.size() == LIMIT) {
                        truncated = true;
                        break;
                    }
                    findings.add(new Finding(rule.kind(), line, page.scanned() ? "medium" : "high",
                            new Evidence(id, page.number(), line)));
                    checklist.add(rule.action());
                    break;
                }
            }
        }
        if (summaryLines.isEmpty()) {
            limitations.add("No readable text was found. Try a clearer scan or paste the text.");
            return new Analysis(id, "insufficient_text", null, List.of(), List.of(), List.copyOf(limitations));
        }
        if (emptyPage) limitations.add("Some pages did not contain readable text.");
        if (truncated) limitations.add("Only the first 24 distinct findings are shown.");
        boolean partial = !limitations.isEmpty();
        if (scanned) limitations.add("Some text came from OCR. Compare important details with the original.");
        if (findings.isEmpty()) limitations.add("Readable text was found, but no supported fields were identified.");
        return new Analysis(id, partial ? "partial" : "complete", shorten(String.join(" ", summaryLines), 450),
                List.copyOf(findings), List.copyOf(checklist), List.copyOf(limitations));
    }

    static String redact(String text) {
        String clean = text;
        for (var pattern : SENSITIVE) clean = pattern.matcher(clean).replaceAll("[redacted]");
        return clean;
    }

    private static String shorten(String value, int limit) {
        int count = value.codePointCount(0, value.length());
        return count <= limit ? value : value.substring(0, value.offsetByCodePoints(0, limit - 1)) + "…";
    }

    private static Rule rule(String kind, String pattern, String action) {
        return new Rule(kind, Pattern.compile(pattern, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE), action);
    }

    private record Rule(String kind, Pattern pattern, String action) {}
    record Evidence(UUID documentId, int page, String excerpt) {}
    record Finding(String kind, String value, String confidence, Evidence evidence) {}
    @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
    record Analysis(UUID documentId, String status, String summary, List<Finding> findings, List<String> checklist,
                    List<String> limitations) {}
}
