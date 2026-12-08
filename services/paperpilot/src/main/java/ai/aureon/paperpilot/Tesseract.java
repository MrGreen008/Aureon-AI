package ai.aureon.paperpilot;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import javax.imageio.ImageIO;
import org.springframework.stereotype.Component;

@Component
class Tesseract {
    static final int TEXT_LIMIT = 12_000;

    String read(BufferedImage image, Duration timeout) throws IOException, InterruptedException {
        var directory = Files.createTempDirectory("paperpilot-");
        var input = directory.resolve("image.png");
        var output = directory.resolve("text.txt");
        Process process = null;
        try {
            if (!ImageIO.write(image, "png", input.toFile())) {
                throw new IOException("Unable to encode OCR image");
            }
            process = new ProcessBuilder("tesseract", input.toString(), "stdout", "-l", "eng+hin+mar")
                    .redirectOutput(output.toFile()).redirectError(ProcessBuilder.Redirect.DISCARD).start();
            if (!process.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS) || process.exitValue() != 0) {
                throw new IOException("OCR did not finish successfully");
            }
            try (var reader = Files.newBufferedReader(output)) {
                char[] characters = new char[TEXT_LIMIT];
                int length = 0;
                while (length < characters.length) {
                    int count = reader.read(characters, length, characters.length - length);
                    if (count < 0) break;
                    length += count;
                }
                return new String(characters, 0, length);
            }
        } finally {
            if (process != null && process.isAlive()) {
                process.destroyForcibly();
            }
            Files.deleteIfExists(input);
            Files.deleteIfExists(output);
            Files.deleteIfExists(directory);
        }
    }
}
