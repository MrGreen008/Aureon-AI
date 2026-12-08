package ai.aureon.paperpilot;

import static org.junit.jupiter.api.Assertions.*;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import javax.imageio.ImageIO;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.encryption.AccessPermission;
import org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

class PaperPilotTest {
    private static final UUID ID = UUID.fromString("00000000-0000-4000-8000-000000000001");
    private final DocumentText documents = new DocumentText(new Tesseract() {
        @Override String read(BufferedImage image, Duration timeout) {
            return "Monthly rent: INR 15000";
        }
    });

    @Test
    void extractsFieldsAndKeepsTheOriginalPageNumbers() throws IOException {
        byte[] bytes = pdf(false, "Deposit: INR 25000", "Notice period: 30 days");
        var analysis = DocumentFindings.analyze(ID, documents.read(bytes, "application/pdf"));
        assertEquals("complete", analysis.status());
        assertEquals(List.of("deposit", "notice_period"), analysis.findings().stream().map(DocumentFindings.Finding::kind).toList());
        assertEquals(List.of(1, 2), analysis.findings().stream().map(finding -> finding.evidence().page()).toList());
        assertTrue(analysis.findings().stream().allMatch(finding -> finding.evidence().documentId().equals(ID)));
    }

    @Test
    void redactsCommonSensitiveIdentifiersBeforeCreatingAnyOutput() {
        var extraction = new DocumentText.Extraction(List.of(new DocumentText.Page(1,
                "Employer: person@example.test\nSalary: INR 15000\nPhone: 98765 43210\nAadhaar: 1234 1234 1234\nAccount number: 12345678901234\nPAN: ABCDE1234F", false)), List.of());
        var result = DocumentFindings.analyze(ID, extraction);
        assertTrue(result.summary().contains("INR 15000"));
        assertTrue(result.summary().contains("[redacted]"));
        for (String secret : List.of("person@example.test", "98765 43210", "1234 1234 1234", "12345678901234", "ABCDE1234F")) {
            assertFalse(result.toString().contains(secret));
        }
    }

    @Test
    void scannedPageUsesOcrConfidenceAndRetainsItsPage() throws IOException {
        var result = DocumentFindings.analyze(ID, documents.read(pdf(false, "Deposit: 25000", null), "application/pdf"));
        assertEquals("medium", result.findings().get(1).confidence());
        assertEquals(2, result.findings().get(1).evidence().page());
        assertTrue(result.limitations().stream().anyMatch(line -> line.contains("OCR")));
    }

    @Test
    void scanBudgetReturnsPartialText() throws IOException {
        var result = DocumentFindings.analyze(ID, documents.read(pdf(false, null, null, null, null, null), "application/pdf"));
        assertEquals("partial", result.status());
        assertTrue(result.limitations().stream().anyMatch(line -> line.contains("Page 5")));
    }

    @Test
    void blankScansWithinTheBudgetDoNotBecomeAnOutage() throws IOException {
        var blankDocuments = new DocumentText(new Tesseract() {
            @Override String read(BufferedImage image, Duration timeout) {
                return "";
            }
        });
        var extraction = blankDocuments.read(pdf(false, null, null, null, null, null), "application/pdf");
        var result = DocumentFindings.analyze(ID, extraction);
        assertEquals("insufficient_text", result.status());
        assertTrue(result.limitations().stream().anyMatch(line -> line.contains("Page 5")));
    }

    @Test
    void reportsInsufficientTextAndAvoidsInventedFindings() {
        var result = DocumentFindings.analyze(ID,
                new DocumentText.Extraction(List.of(new DocumentText.Page(1, "---", true)), List.of()));
        assertEquals("insufficient_text", result.status());
        assertNull(result.summary());
        assertTrue(result.findings().isEmpty());
        assertTrue(result.checklist().isEmpty());
    }

    @Test
    void rejectsEncryptedOversizedAndMalformedPdfs() throws IOException {
        assertProblem(422, "encrypted_document", pdf(true, "Rent: 15000"), "application/pdf");
        assertProblem(422, "page_limit", pdf(false, new String[21]), "application/pdf");
        assertProblem(422, "unreadable_document", "%PDF-broken".getBytes(java.nio.charset.StandardCharsets.US_ASCII), "application/pdf");
    }

    @Test
    void validatesImageSignatureTypeAndDimensionsBeforeOcr() throws IOException {
        var output = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(7001, 1, BufferedImage.TYPE_BYTE_GRAY), "png", output);
        byte[] image = output.toByteArray();
        assertProblem(422, "image_dimensions", image, "image/png");
        assertProblem(415, "invalid_media_type", image, "image/jpeg");
        assertProblem(415, "invalid_media_type", new byte[]{1, 2, 3}, "image/png");
    }

    @Test
    void rejectsConcurrentWorkAndReleasesTheSlotAfterward() throws Exception {
        var started = new CountDownLatch(1);
        var complete = new CountDownLatch(1);
        var parser = new DocumentText(new Tesseract()) {
            @Override Extraction read(byte[] bytes, String type) {
                started.countDown();
                try {
                    assertTrue(complete.await(5, TimeUnit.SECONDS));
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new AssertionError(e);
                }
                return new Extraction(List.of(new Page(1, "Rent: 15000", false)), List.of());
            }
        };
        var controller = new DocumentController(parser);
        var file = new MockMultipartFile("file", "synthetic.pdf", "application/pdf", new byte[]{1});
        var executor = Executors.newSingleThreadExecutor();
        try {
            var request = executor.submit(() -> controller.analyze(ID, file, "application/pdf", null));
            assertTrue(started.await(5, TimeUnit.SECONDS));
            var busy = assertThrows(DocumentProblem.class, () -> controller.analyze(ID, null, null, "Rent: 15000"));
            assertEquals(429, busy.getStatusCode().value());
            complete.countDown();
            assertEquals("complete", request.get(5, TimeUnit.SECONDS).status());
            assertEquals("complete", controller.analyze(ID, null, null, "Rent: 15000").status());
        } finally {
            complete.countDown();
            executor.shutdownNow();
        }
    }

    private void assertProblem(int status, String code, byte[] bytes, String type) {
        var failure = assertThrows(DocumentProblem.class, () -> documents.read(bytes, type));
        assertEquals(status, failure.getStatusCode().value());
        assertEquals(code, failure.getBody().getProperties().get("code"));
    }

    private static byte[] pdf(boolean encrypted, String... lines) throws IOException {
        try (var document = new PDDocument(); var output = new ByteArrayOutputStream()) {
            for (String line : lines) {
                var page = new PDPage();
                document.addPage(page);
                if (line == null) continue;
                try (var content = new PDPageContentStream(document, page)) {
                    content.beginText();
                    content.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 16);
                    content.newLineAtOffset(60, 700);
                    content.showText(line);
                    content.endText();
                }
            }
            if (encrypted) document.protect(new StandardProtectionPolicy("owner test", "reader test", new AccessPermission()));
            document.save(output);
            return output.toByteArray();
        }
    }
}
