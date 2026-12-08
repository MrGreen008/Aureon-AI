package ai.aureon.paperpilot;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.Writer;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
class DocumentText {
    private static final long MAX_PIXELS = 8_000_000;
    private static final int MAX_PAGES = 20;
    private static final int MAX_SCAN_PAGES = 4;
    private final Tesseract ocr;

    DocumentText(Tesseract ocr) {
        this.ocr = ocr;
    }

    Extraction read(byte[] bytes, String claimedType) {
        String actualType = verifyMediaType(bytes, claimedType);
        try {
            return actualType.equals("application/pdf") ? pdf(bytes) : image(bytes, actualType);
        } catch (InvalidPasswordException e) {
            throw unreadable("encrypted_document", "Password-protected PDFs are unsupported.");
        } catch (IOException e) {
            throw unreadable("unreadable_document", "The file could not be read as a supported document.");
        }
    }

    String inspect(byte[] bytes, String claimedType) {
        String type = verifyMediaType(bytes, claimedType);
        try {
            if (type.equals("application/pdf")) {
                try (var document = Loader.loadPDF(bytes)) {
                    validatePdf(document);
                }
            } else {
                withImage(bytes, type, reader -> null);
            }
            return type;
        } catch (InvalidPasswordException e) {
            throw unreadable("encrypted_document", "Password-protected PDFs are unsupported.");
        } catch (IOException e) {
            throw unreadable("unreadable_document", "The file could not be read as a supported document.");
        }
    }

    private static String verifyMediaType(byte[] bytes, String claimedType) {
        String actualType = mediaType(bytes);
        if (actualType == null || claimedType != null && !claimedType.equals("application/octet-stream")
                && !actualType.equalsIgnoreCase(claimedType)) {
            throw new DocumentProblem(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "invalid_media_type",
                    "Supply a PDF, PNG, or JPEG with a matching media type.");
        }
        return actualType;
    }

    private Extraction pdf(byte[] bytes) throws IOException {
        var pages = new ArrayList<Page>();
        var limitations = new ArrayList<String>();
        try (var document = Loader.loadPDF(bytes)) {
            validatePdf(document);
            var renderer = new PDFRenderer(document);
            renderer.setSubsamplingAllowed(true);
            var stripper = new PDFTextStripper();
            stripper.setSortByPosition(true);
            int scanPages = 0;
            long deadline = System.nanoTime() + Duration.ofSeconds(35).toNanos();
            for (int page = 1; page <= document.getNumberOfPages(); page++) {
                if (System.nanoTime() >= deadline) {
                    limitations.add("The processing budget was reached before the remaining pages could be read.");
                    break;
                }
                var writer = new PageWriter();
                stripper.setStartPage(page);
                stripper.setEndPage(page);
                stripper.writeText(document, writer);
                if (writer.truncated) {
                    limitations.add("Page " + page + " exceeded the text limit.");
                }
                String text = writer.text.toString();
                if (hasText(text)) {
                    pages.add(new Page(page, text, false));
                    continue;
                }
                if (scanPages++ >= MAX_SCAN_PAGES) {
                    limitations.add("Page " + page + " exceeded the scanned-page budget.");
                    continue;
                }
                try {
                    var crop = document.getPage(page - 1).getCropBox();
                    float side = Math.max(crop.getWidth(), crop.getHeight());
                    if (!Float.isFinite(side) || side <= 0) {
                        throw new IOException("Invalid page dimensions");
                    }
                    var image = renderer.renderImage(page - 1, Math.min(2.25f, 2_000 / side), ImageType.GRAY);
                    long remaining = deadline - System.nanoTime();
                    if (remaining <= 0) {
                        limitations.add("Page " + page + " reached the OCR time limit.");
                    } else {
                        pages.add(new Page(page, recognize(image, Duration.ofNanos(Math.min(remaining,
                                Duration.ofSeconds(8).toNanos()))), true));
                    }
                } catch (DocumentProblem | IOException e) {
                    limitations.add("Page " + page + " could not be read by OCR.");
                }
            }
        }
        if (pages.isEmpty() && !limitations.isEmpty()) {
            throw unavailable();
        }
        return new Extraction(pages, limitations);
    }

    private static void validatePdf(PDDocument document) {
        if (document.isEncrypted()) throw unreadable("encrypted_document", "Password-protected PDFs are unsupported.");
        if (document.getNumberOfPages() < 1 || document.getNumberOfPages() > MAX_PAGES) {
            throw unreadable("page_limit", "Use a PDF with between 1 and 20 pages.");
        }
    }

    private Extraction image(byte[] bytes, String type) throws IOException {
        return withImage(bytes, type, reader -> new Extraction(
                List.of(new Page(1, recognize(reader.read(0), Duration.ofSeconds(12)), true)), List.of()));
    }

    private static <T> T withImage(byte[] bytes, String type, ImageOperation<T> operation) throws IOException {
        try (var input = new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes))) {
            var readers = ImageIO.getImageReadersByMIMEType(type);
            if (!readers.hasNext()) {
                throw new IOException("No image reader");
            }
            var reader = readers.next();
            try {
                reader.setInput(input, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (width < 1 || height < 1 || width > 7_000 || height > 7_000 || (long) width * height > MAX_PIXELS) {
                    throw unreadable("image_dimensions", "Use an image of up to 8 megapixels and 7,000 pixels on either side.");
                }
                return operation.process(reader);
            } finally {
                reader.dispose();
            }
        }
    }

    private interface ImageOperation<T> {
        T process(javax.imageio.ImageReader reader) throws IOException;
    }

    private String recognize(BufferedImage image, Duration timeout) {
        try {
            return ocr.read(image, timeout);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw unavailable();
        } catch (IOException e) {
            throw unavailable();
        } finally {
            image.flush();
        }
    }

    static boolean hasText(String text) {
        return text.codePoints().filter(Character::isLetterOrDigit).limit(3).count() == 3;
    }

    private static String mediaType(byte[] bytes) {
        if (startsWith(bytes, 0x25, 0x50, 0x44, 0x46, 0x2d)) return "application/pdf";
        if (startsWith(bytes, 0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a)) return "image/png";
        if (startsWith(bytes, 0xff, 0xd8, 0xff)) return "image/jpeg";
        return null;
    }

    private static boolean startsWith(byte[] bytes, int... signature) {
        if (bytes.length < signature.length) return false;
        for (int index = 0; index < signature.length; index++) {
            if (Byte.toUnsignedInt(bytes[index]) != signature[index]) return false;
        }
        return true;
    }

    private static DocumentProblem unreadable(String code, String detail) {
        return new DocumentProblem(HttpStatus.UNPROCESSABLE_CONTENT, code, detail);
    }

    private static DocumentProblem unavailable() {
        return new DocumentProblem(HttpStatus.SERVICE_UNAVAILABLE, "ocr_unavailable",
                "OCR could not complete this document. Try a smaller or text-based file.");
    }

    record Page(int number, String text, boolean scanned) {}
    record Extraction(List<Page> pages, List<String> limitations) {}

    private static final class PageWriter extends Writer {
        private final StringBuilder text = new StringBuilder();
        private boolean truncated;

        @Override
        public void write(char[] value, int offset, int length) {
            int amount = Math.min(length, Tesseract.TEXT_LIMIT - text.length());
            text.append(value, offset, amount);
            truncated |= amount < length;
        }

        @Override public void flush() {}
        @Override public void close() {}
    }
}
