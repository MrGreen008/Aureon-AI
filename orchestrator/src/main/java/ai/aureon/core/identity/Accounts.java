package ai.aureon.core.identity;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.ErrorResponseException;

@Service
class Accounts {
    private final JdbcClient database;
    private final PasswordEncoder passwords;
    private final String dummyPasswordHash;

    Accounts(JdbcClient database, PasswordEncoder passwords) {
        this.database = database;
        this.passwords = passwords;
        this.dummyPasswordHash = passwords.encode(UUID.randomUUID().toString());
    }

    Account signup(String email, String password) {
        validatePassword(password);
        var account = new Account(UUID.randomUUID(), normalizeEmail(email));
        int inserted = database.sql("""
                INSERT INTO accounts (id, email, password_hash)
                VALUES (:id, :email, :passwordHash)
                ON CONFLICT (email) DO NOTHING
                """)
                .param("id", account.id())
                .param("email", account.email())
                .param("passwordHash", passwords.encode(password))
                .update();
        if (inserted == 0) {
            throw problem(HttpStatus.CONFLICT, "email_unavailable", "This email cannot be registered.");
        }
        return account;
    }

    UUID authenticate(String email, String password) {
        validatePassword(password);
        var credentials = database.sql("SELECT id, password_hash FROM accounts WHERE email = :email")
                .param("email", normalizeEmail(email))
                .query((row, index) -> new Credentials(row.getObject("id", UUID.class), row.getString("password_hash")))
                .optional();
        String passwordHash = credentials.map(Credentials::passwordHash).orElse(dummyPasswordHash);
        if (!passwords.matches(password, passwordHash) || credentials.isEmpty()) {
            throw problem(HttpStatus.UNAUTHORIZED, "invalid_credentials", "The email or password is incorrect.");
        }
        return credentials.orElseThrow().id();
    }

    Account find(UUID id) {
        return database.sql("SELECT id, email FROM accounts WHERE id = :id")
                .param("id", id)
                .query((row, index) -> new Account(row.getObject("id", UUID.class), row.getString("email")))
                .optional()
                .orElseThrow(() -> problem(HttpStatus.UNAUTHORIZED, "account_unavailable", "The account is unavailable."));
    }

    private static void validatePassword(String password) {
        if (password.codePointCount(0, password.length()) < 12 || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw problem(HttpStatus.BAD_REQUEST, "invalid_password",
                    "Use at least 12 characters and no more than 72 UTF-8 bytes.");
        }
    }

    private static String normalizeEmail(String email) {
        String normalized = email.toLowerCase(Locale.ROOT);
        if (normalized.length() > 254) {
            throw problem(HttpStatus.BAD_REQUEST, "invalid_email", "The email is too long.");
        }
        return normalized;
    }

    private static ErrorResponseException problem(HttpStatus status, String code, String detail) {
        var problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setProperty("code", code);
        return new ErrorResponseException(status, problem, null);
    }

    record Account(UUID id, String email) {}

    private record Credentials(UUID id, String passwordHash) {}
}
