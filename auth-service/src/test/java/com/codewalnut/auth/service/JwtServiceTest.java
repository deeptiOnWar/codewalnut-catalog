package com.codewalnut.auth.service;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.List;

import static org.assertj.core.api.Assertions.*;

class JwtServiceTest {

    private static final String SECRET = "ThisIsAVeryLongSecretKeyForJWTSigningThatIsAtLeast256BitsLong12345";
    private static final String ISSUER = "codewalnut-catalog";

    private JwtService jwtService;
    private SecretKey key;

    @BeforeEach
    void setUp() {
        jwtService = new JwtService(SECRET, 30, ISSUER);
        key = Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    @DisplayName("Token carries correct subject, issuer and roles claim")
    void generatedToken_hasCorrectClaims() {
        String token = jwtService.generateToken("viewer", "VIEWER");
        Claims claims = Jwts.parser().verifyWith(key).build()
                .parseSignedClaims(token).getPayload();

        assertThat(claims.getSubject()).isEqualTo("viewer");
        assertThat(claims.getIssuer()).isEqualTo(ISSUER);
        @SuppressWarnings("unchecked")
        List<String> roles = claims.get("roles", List.class);
        assertThat(roles).containsExactly("VIEWER");
    }

    @Test
    @DisplayName("Token expiry is approximately 30 minutes from now")
    void token_expiresIn30Minutes() {
        long before = System.currentTimeMillis();
        String token = jwtService.generateToken("admin", "ADMIN");
        long after = System.currentTimeMillis();

        Claims claims = Jwts.parser().verifyWith(key).build()
                .parseSignedClaims(token).getPayload();
        long expiryMs = claims.getExpiration().getTime();

        assertThat(expiryMs).isBetween(before + 29 * 60 * 1000L, after + 31 * 60 * 1000L);
    }

    @Test
    @DisplayName("Expired token throws ExpiredJwtException")
    void expiredToken_throws() {
        String expired = Jwts.builder()
                .subject("viewer")
                .issuer(ISSUER)
                .issuedAt(new Date(System.currentTimeMillis() - 2000))
                .expiration(new Date(System.currentTimeMillis() - 1000))
                .claim("roles", List.of("VIEWER"))
                .signWith(key)
                .compact();

        assertThatThrownBy(() ->
                Jwts.parser().verifyWith(key).build().parseSignedClaims(expired)
        ).isInstanceOf(ExpiredJwtException.class);
    }

    @Test
    @DisplayName("Token signed with wrong key fails signature verification")
    void wrongKeyToken_fails() {
        SecretKey wrongKey = Keys.hmacShaKeyFor(
                "WrongKeyWrongKeyWrongKeyWrongKeyWrongKeyWrongKey!!".getBytes(StandardCharsets.UTF_8));
        String token = Jwts.builder()
                .subject("viewer").issuer(ISSUER)
                .expiration(new Date(System.currentTimeMillis() + 60000))
                .signWith(wrongKey).compact();

        assertThatThrownBy(() ->
                Jwts.parser().verifyWith(key).build().parseSignedClaims(token)
        ).isInstanceOf(io.jsonwebtoken.security.SignatureException.class);
    }
}
