package com.codewalnut.auth;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;

import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class TokenServiceTest {

    private static final String SECRET = "ThisIsAVeryLongSecretKeyForJWTSigningThatIsAtLeast256BitsLong12345";
    private TokenService tokenService;
    private JwtDecoder decoder;

    @BeforeEach
    void setUp() {
        var key = new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        var encoder = new NimbusJwtEncoder(new ImmutableSecret<>(key));
        tokenService = new TokenService(encoder);
        decoder = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
    }

    @Test @DisplayName("Token carries correct subject, issuer and roles claim")
    void token_hasCorrectClaims() {
        var account = new UserAccount("viewer", "hash", "VIEWER");
        String token = tokenService.issue(account);
        Jwt jwt = decoder.decode(token);
        assertThat(jwt.getSubject()).isEqualTo("viewer");
        assertThat(jwt.getIssuer().toString()).isEqualTo("https://codewalnut-catalog");
        assertThat(jwt.getClaimAsStringList("roles")).containsExactly("VIEWER");
    }

    @Test @DisplayName("Token expires approximately 30 minutes from now")
    void token_expiresIn30Minutes() {
        Instant before = Instant.now();
        String token = tokenService.issue(new UserAccount("admin", "hash", "ADMIN"));
        Jwt jwt = decoder.decode(token);
        assertThat(jwt.getExpiresAt()).isBetween(before.plusSeconds(1795), before.plusSeconds(1805));
    }

    @Test @DisplayName("Wrong key causes signature verification failure")
    void wrongKey_fails() {
        var wrongKey = new SecretKeySpec("WrongKeyWrongKeyWrongKeyWrongKeyWrongKeyWrongKey!!".getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        JwtDecoder wrongDecoder = NimbusJwtDecoder.withSecretKey(wrongKey).macAlgorithm(MacAlgorithm.HS256).build();
        String token = tokenService.issue(new UserAccount("viewer", "hash", "VIEWER"));
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> wrongDecoder.decode(token))
                .isInstanceOf(JwtException.class);
    }
}
