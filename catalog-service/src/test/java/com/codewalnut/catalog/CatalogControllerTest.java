package com.codewalnut.catalog;

import com.codewalnut.catalog.service.SearchResponse;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.*;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.test.context.TestPropertySource;

import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestPropertySource(properties = {
    "spring.data.mongodb.uri=mongodb://localhost:27017/catalog-test-db",
    "app.jwt-secret=ThisIsAVeryLongSecretKeyForJWTSigningThatIsAtLeast256BitsLong12345"
})
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class CatalogControllerTest {

    private static final String SECRET = "ThisIsAVeryLongSecretKeyForJWTSigningThatIsAtLeast256BitsLong12345";

    @Autowired TestRestTemplate rest;
    @LocalServerPort int port;

    private String viewerToken;
    private String adminToken;

    @BeforeAll
    void setUp() {
        var key = new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        var encoder = new NimbusJwtEncoder(new ImmutableSecret<>(key));
        viewerToken = mint(encoder, "viewer", "VIEWER");
        adminToken  = mint(encoder, "admin",  "ADMIN");
    }

    private String mint(NimbusJwtEncoder encoder, String subject, String role) {
        Instant now = Instant.now();
        var claims = JwtClaimsSet.builder()
                .issuer("https://codewalnut-catalog").subject(subject)
                .issuedAt(now).expiresAt(now.plusSeconds(1800))
                .claim("roles", List.of(role)).build();
        return encoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
    }

    private HttpHeaders bearer(String token) {
        var h = new HttpHeaders(); h.setBearerAuth(token); return h;
    }

    // A2 — auth enforcement
    @Test @DisplayName("A2 — missing token → 401")
    void missingToken_401() {
        assertThat(rest.getForEntity("/api/products/search", Map.class).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test @DisplayName("A2 — expired token → 401")
    void expiredToken_401() {
        var key = new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        var encoder = new NimbusJwtEncoder(new ImmutableSecret<>(key));
        // expire 70 seconds in the past to exceed NimbusJwtDecoder's default 60s clock skew
        Instant past = Instant.now().minusSeconds(120);
        var claims = JwtClaimsSet.builder().issuer("https://codewalnut-catalog").subject("viewer")
                .issuedAt(past).expiresAt(past.plusSeconds(1))
                .claim("roles", List.of("VIEWER")).build();
        String expired = encoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
        var req = new HttpEntity<>(bearer(expired));
        assertThat(rest.exchange("/api/products/search", HttpMethod.GET, req, Map.class).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test @DisplayName("A2 — viewer PATCH visibility → 403")
    void viewerPatch_403() {
        var req = new HttpEntity<>(Map.of("active", false), bearer(viewerToken));
        assertThat(rest.exchange("/api/products/FIX-001/visibility", HttpMethod.PATCH, req, Map.class).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test @DisplayName("A2 — admin hide → 204; unhide → 204")
    void adminHideUnhide_204() {
        var hide   = new HttpEntity<>(Map.of("active", false), bearer(adminToken));
        var unhide = new HttpEntity<>(Map.of("active", true),  bearer(adminToken));
        assertThat(rest.exchange("/api/products/FIX-002/visibility", HttpMethod.PATCH, hide,   Void.class).getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        assertThat(rest.exchange("/api/products/FIX-002/visibility", HttpMethod.PATCH, unhide, Void.class).getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
    }

    @Test @DisplayName("A2 — unknown product → 404")
    void unknownId_404() {
        var req = new HttpEntity<>(Map.of("active", false), bearer(adminToken));
        assertThat(rest.exchange("/api/products/NONEXISTENT-999/visibility", HttpMethod.PATCH, req, Map.class).getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);
    }

    // A3
    @Test @DisplayName("A3 — q=' ALPHA ', category=TOOLS → FIX-001/002/003 only")
    void a3_alphaTools() {
        var req = new HttpEntity<>(bearer(viewerToken));
        var res = rest.exchange("/api/products/search?q= ALPHA &category=TOOLS&size=100", HttpMethod.GET, req, SearchResponse.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        var ids = res.getBody().items().stream().map(SearchResponse.ProductView::id).toList();
        assertThat(ids).containsExactly("FIX-001", "FIX-002", "FIX-003");
        assertThat(ids).doesNotContain("FIX-004");
    }

    // A4
    @Test @DisplayName("A4 — q=A+B → FIX-005 only (literal)")
    void a4_plusLiteral() {
        // Build URI manually to avoid TestRestTemplate treating '+' as space
        var uri = org.springframework.web.util.UriComponentsBuilder
                .fromUriString("/api/products/search")
                .queryParam("q", "A+B")
                .build(true).toUri();
        var req = new HttpEntity<>(bearer(viewerToken));
        var res = rest.exchange(uri, HttpMethod.GET, req, SearchResponse.class);
        assertThat(res.getBody().items().stream().map(SearchResponse.ProductView::id).toList())
                .containsExactly("FIX-005");
    }

    @Test @DisplayName("A4 — q=.* → 0 results")
    void a4_regexChars_zero() {
        var req = new HttpEntity<>(bearer(viewerToken));
        assertThat(rest.exchange("/api/products/search?q=.*", HttpMethod.GET, req, SearchResponse.class)
                .getBody().total()).isEqualTo(0L);
    }

    // A5
    @Test @DisplayName("A5 — OFFICE + alpha → FIX-007")
    void a5_officeAlpha() {
        var req = new HttpEntity<>(bearer(viewerToken));
        var ids = rest.exchange("/api/products/search?q=alpha&category=OFFICE", HttpMethod.GET, req, SearchResponse.class)
                .getBody().items().stream().map(SearchResponse.ProductView::id).toList();
        assertThat(ids).containsExactly("FIX-007");
    }

    @Test @DisplayName("A5 — invalid category TO → 400")
    void a5_badCategory_400() {
        var req = new HttpEntity<>(bearer(viewerToken));
        assertThat(rest.exchange("/api/products/search?category=TO", HttpMethod.GET, req, Map.class).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
    }

    // A6
    @Test @DisplayName("A6 — page=0 size=2 → FIX-001/002, total=3, totalPages=2")
    void a6_page0() {
        var req = new HttpEntity<>(bearer(viewerToken));
        var body = rest.exchange("/api/products/search?q=alpha&category=TOOLS&size=2&page=0", HttpMethod.GET, req, SearchResponse.class).getBody();
        assertThat(body.items().get(0).id()).isEqualTo("FIX-001");
        assertThat(body.items().get(1).id()).isEqualTo("FIX-002");
        assertThat(body.total()).isEqualTo(3L);
        assertThat(body.totalPages()).isEqualTo(2L);
    }

    @Test @DisplayName("A6 — page=1 → FIX-003")
    void a6_page1() {
        var req = new HttpEntity<>(bearer(viewerToken));
        var body = rest.exchange("/api/products/search?q=alpha&category=TOOLS&size=2&page=1", HttpMethod.GET, req, SearchResponse.class).getBody();
        assertThat(body.items()).hasSize(1);
        assertThat(body.items().get(0).id()).isEqualTo("FIX-003");
    }

    @Test @DisplayName("A6 — page=2 → empty, total=3")
    void a6_page2_empty() {
        var req = new HttpEntity<>(bearer(viewerToken));
        var body = rest.exchange("/api/products/search?q=alpha&category=TOOLS&size=2&page=2", HttpMethod.GET, req, SearchResponse.class).getBody();
        assertThat(body.items()).isEmpty();
        assertThat(body.total()).isEqualTo(3L);
    }

    // A7
    @Test @DisplayName("A7 — negative page → 400")
    void a7_negativePage() { assertBadRequest("/api/products/search?page=-1"); }

    @Test @DisplayName("A7 — page=1001 → 400")
    void a7_page1001()     { assertBadRequest("/api/products/search?page=1001"); }

    @Test @DisplayName("A7 — size=0 → 400")
    void a7_size0()        { assertBadRequest("/api/products/search?size=0"); }

    @Test @DisplayName("A7 — size=101 → 400")
    void a7_size101()      { assertBadRequest("/api/products/search?size=101"); }

    @Test @DisplayName("A7 — q > 80 chars → 400")
    void a7_qTooLong()     { assertBadRequest("/api/products/search?q=" + "a".repeat(81)); }

    @Test @DisplayName("A7 — non-numeric size → 400")
    void a7_nonNumericSize() { assertBadRequest("/api/products/search?size=abc"); }

    @Test @DisplayName("A7 — no match → total=0, totalPages=0")
    void a7_noResults() {
        var req = new HttpEntity<>(bearer(viewerToken));
        var body = rest.exchange("/api/products/search?q=zzznomatch", HttpMethod.GET, req, SearchResponse.class).getBody();
        assertThat(body.total()).isEqualTo(0L);
        assertThat(body.totalPages()).isEqualTo(0L);
    }

    // Encoding edge cases
    @Test @DisplayName("Encoding — q=%20 (URL-encoded space) normalises correctly")
    void q_percentEncodedSpace() {
        var req = new HttpEntity<>(bearer(viewerToken));
        // %20 is a space — 'alpha%20drill' normalises to 'alpha drill' which has no prefix match (no product named 'alpha drill ...')
        // but it must NOT return 500 — it returns 200 with total 0
        var res = rest.exchange("/api/products/search?q=alpha%20drill", HttpMethod.GET, req, SearchResponse.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test @DisplayName("Encoding — q=%zz (malformed escape) → 400")
    void q_malformedEscape_400() throws IOException {
        // TestRestTemplate re-encodes % to %25, so %zz never reaches URLDecoder.
        // Use raw HttpURLConnection to send the literal malformed escape.
        HttpURLConnection conn = (HttpURLConnection)
                new URL("http://localhost:" + port + "/api/products/search?q=%zz").openConnection();
        conn.setRequestProperty("Authorization", "Bearer " + viewerToken);
        conn.setRequestMethod("GET");
        assertThat(conn.getResponseCode()).isEqualTo(400);
        conn.disconnect();
    }

    @Test @DisplayName("Routing — unknown path → 403 (security deny-all)")
    void unknownPath_403() {
        var req = new HttpEntity<>(bearer(viewerToken));
        // SecurityConfig uses anyRequest().denyAll() so unknown paths get 403
        assertThat(rest.exchange("/api/products/unknown-path", HttpMethod.GET, req, Map.class).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test @DisplayName("Routing — wrong method on search → 405 (method not allowed)")
    void wrongMethodOnSearch_403() {
        var req = new HttpEntity<>(bearer(viewerToken));
        // POST to the search endpoint: Spring MVC detects the method mismatch and
        // GlobalExceptionHandler.handleMethodNotAllowed returns 405.
        assertThat(rest.exchange("/api/products/search", HttpMethod.POST, req, Map.class).getStatusCode())
                .isEqualTo(HttpStatus.METHOD_NOT_ALLOWED);
    }

    private void assertBadRequest(String url) {
        var req = new HttpEntity<>(bearer(viewerToken));
        assertThat(rest.exchange(url, HttpMethod.GET, req, Map.class).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
    }
}
