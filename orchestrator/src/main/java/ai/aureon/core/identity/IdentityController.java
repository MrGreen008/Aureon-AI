package ai.aureon.core.identity;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
class IdentityController {
    private static final Duration TOKEN_LIFETIME = Duration.ofMinutes(15);

    private final Accounts accounts;
    private final IdentityTokens tokens;
    private final RSAKey identityKey;

    IdentityController(Accounts accounts, IdentityTokens tokens, RSAKey identityKey) {
        this.accounts = accounts;
        this.tokens = tokens;
        this.identityKey = identityKey;
    }

    @PostMapping(value = "/api/v1/auth/signup", consumes = "application/json")
    @ResponseStatus(HttpStatus.CREATED)
    Accounts.Account signup(@Valid @RequestBody Credentials credentials) {
        return accounts.signup(credentials.email(), credentials.password());
    }

    @PostMapping(value = "/api/v1/auth/login", consumes = "application/json")
    AccessToken login(@Valid @RequestBody Credentials credentials) {
        var accountId = accounts.authenticate(credentials.email(), credentials.password());
        return new AccessToken(tokens.userToken(accountId, TOKEN_LIFETIME), "Bearer", TOKEN_LIFETIME.toSeconds());
    }

    @GetMapping("/api/v1/auth/me")
    Accounts.Account me(@AuthenticationPrincipal Jwt token) {
        return accounts.find(UUID.fromString(token.getSubject()));
    }

    @GetMapping("/internal/v1/identity/jwks")
    Map<String, Object> publicKeys() {
        return new JWKSet(identityKey.toPublicJWK()).toJSONObject();
    }

    @ExceptionHandler({MethodArgumentNotValidException.class, HttpMessageNotReadableException.class})
    ProblemDetail invalidBody() {
        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Supply a valid email and password.");
        problem.setProperty("code", "invalid_request");
        return problem;
    }

    record Credentials(@NotBlank @Email @Size(max = 254) String email, @NotBlank @Size(max = 72) String password) {}

    record AccessToken(String accessToken, String tokenType, long expiresIn) {}
}
