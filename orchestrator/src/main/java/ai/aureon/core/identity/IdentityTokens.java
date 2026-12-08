package ai.aureon.core.identity;

import com.nimbusds.jose.jwk.RSAKey;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Component;

@Component
public class IdentityTokens {
    private final JwtEncoder encoder;
    private final JwsHeader header;
    private final String issuer;
    private final String userAudience;

    IdentityTokens(JwtEncoder encoder, RSAKey key, @Value("${aureon.identity.issuer}") String issuer,
            @Value("${aureon.identity.audience}") String userAudience) {
        this.encoder = encoder;
        this.header = JwsHeader.with(SignatureAlgorithm.RS256).keyId(key.getKeyID()).build();
        this.issuer = issuer;
        this.userAudience = userAudience;
    }

    String userToken(UUID id, Duration lifetime) {
        return encode(claims(id.toString(), userAudience, lifetime).build());
    }

    public String paperPilotToken() {
        return encode(claims("aureon-core", "paperpilot", Duration.ofSeconds(75))
                .claim("scope", "document:analyze").build());
    }

    public String workflowToken(String audience) {
        if (!List.of("lifebridge", "scamshield", "accessai").contains(audience)) {
            throw new IllegalArgumentException("Unsupported workflow audience");
        }
        return encode(claims("aureon-core", audience, Duration.ofSeconds(60))
                .claim("scope", audience + ":run").build());
    }

    private JwtClaimsSet.Builder claims(String subject, String audience, Duration lifetime) {
        var now = Instant.now();
        return JwtClaimsSet.builder().issuer(issuer).subject(subject).audience(List.of(audience))
                .issuedAt(now).expiresAt(now.plus(lifetime));
    }

    private String encode(JwtClaimsSet claims) {
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }
}
