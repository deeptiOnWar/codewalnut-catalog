package com.codewalnut.catalog.controller;

import com.codewalnut.catalog.dto.SearchResponse;
import com.codewalnut.catalog.dto.VisibilityRequest;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.*;
import org.springframework.test.context.TestPropertySource;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Integration tests that run against the real security filter chain and a real
 * local MongoDB instance (catalog-test-db). Covers spec acceptance criteria
 * A2–A7 at the HTTP level.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestPropertySource(properties = "spring.data.mongodb.uri=mongodb://localhost:27017/catalog-test-db")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ProductControllerTest {

    private static final String SECRET = "ThisIsAVeryLongSecretKeyForJWTSigningThatIsAtLeast256BitsLong12345";
    private static final String ISSUER = "codewalnut-catalog";

    @Autowired
    private TestRestTemplate restTemplate;

    private String viewerToken;
    private String adminToken;

    @BeforeAll
    void setUp() {
        SecretKey key = Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8));
        Date now    = new Date();
        Date expiry = new Date(now.getTime() + 30 * 60 * 1000L);

        viewerToken = Jwts.builder().subject("viewer").issuer(ISSUER)
                .issuedAt(now).expiration(expiry)
                .claim("roles", List.of("VIEWER")).signWith(key).compact();

        adminToken = Jwts.builder().subject("admin").issuer(ISSUER)
                .issuedAt(now).expiration(expiry)
                .claim("roles", List.of("ADMIN")).signWith(key).compact();
    }

    private HttpHeaders bearerHeaders(String token) {
        HttpHeaders h = new HttpHeaders();
        h.setBearerAuth(token);
        return h;
    }

    // ---- A2: auth/role enforcement ----

    @Test
    @DisplayName("A2 — missing token returns 401")
    void a2_missingToken_returns401() {
        assertThat(restTemplate.getForEntity("/api/products/search", Map.class)
                .getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    @DisplayName("A2 — expired token returns 401")
    void a2_expiredToken_returns401() {
        SecretKey key = Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8));
        String expired = Jwts.builder().subject("viewer").issuer(ISSUER)
                .issuedAt(new Date(System.currentTimeMillis() - 2000))
                .expiration(new Date(System.currentTimeMillis() - 1000))
                .claim("roles", List.of("VIEWER")).signWith(key).compact();

        HttpEntity<?> req = new HttpEntity<>(bearerHeaders(expired));
        assertThat(restTemplate.exchange("/api/products/search", HttpMethod.GET, req, Map.class)
                .getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    @DisplayName("A2 — viewer calling PATCH /visibility returns 403")
    void a2_viewerPatch_returns403() {
        VisibilityRequest body = new VisibilityRequest();
        body.setActive(false);
        HttpEntity<VisibilityRequest> req = new HttpEntity<>(body, bearerHeaders(viewerToken));
        assertThat(restTemplate.exchange("/api/products/FIX-001/visibility",
                HttpMethod.PATCH, req, Map.class)
                .getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    @DisplayName("A2 — admin hide returns 204; unhide also returns 204")
    void a2_adminHideUnhide_returns204() {
        VisibilityRequest hide = new VisibilityRequest();
        hide.setActive(false);
        ResponseEntity<Void> hideRes = restTemplate.exchange("/api/products/FIX-002/visibility",
                HttpMethod.PATCH, new HttpEntity<>(hide, bearerHeaders(adminToken)), Void.class);
        assertThat(hideRes.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);

        VisibilityRequest unhide = new VisibilityRequest();
        unhide.setActive(true);
        ResponseEntity<Void> unhideRes = restTemplate.exchange("/api/products/FIX-002/visibility",
                HttpMethod.PATCH, new HttpEntity<>(unhide, bearerHeaders(adminToken)), Void.class);
        assertThat(unhideRes.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
    }

    @Test
    @DisplayName("A2 — unknown product id returns 404")
    void a2_unknownId_returns404() {
        VisibilityRequest body = new VisibilityRequest();
        body.setActive(false);
        assertThat(restTemplate.exchange("/api/products/NONEXISTENT-999/visibility",
                HttpMethod.PATCH, new HttpEntity<>(body, bearerHeaders(adminToken)), Map.class)
                .getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    // ---- A3: q=" ALPHA ", category=TOOLS → FIX-001, FIX-002, FIX-003; never FIX-004 ----

    @Test
    @DisplayName("A3 — trimmed ALPHA with TOOLS returns FIX-001/002/003 in order, excludes FIX-004")
    void a3_alphaTools_correctFixtures() {
        HttpEntity<?> req = new HttpEntity<>(bearerHeaders(viewerToken));
        ResponseEntity<SearchResponse> res = restTemplate.exchange(
                "/api/products/search?q= ALPHA &category=TOOLS&size=100",
                HttpMethod.GET, req, SearchResponse.class);

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        List<String> ids = res.getBody().getItems().stream().map(i -> i.getId()).toList();
        assertThat(ids).containsExactly("FIX-001", "FIX-002", "FIX-003");
        assertThat(ids).doesNotContain("FIX-004");
    }

    // ---- A4: q="A+B" → FIX-005 only; q=".*" → zero results ----

    @Test
    @DisplayName("A4 — q=A+B returns only FIX-005 (literal, not regex)")
    void a4_plusSign_literalMatch() {
        HttpEntity<?> req = new HttpEntity<>(bearerHeaders(viewerToken));
        ResponseEntity<SearchResponse> res = restTemplate.exchange(
                "/api/products/search?q=A%2BB",
                HttpMethod.GET, req, SearchResponse.class);

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        List<String> ids = res.getBody().getItems().stream().map(i -> i.getId()).toList();
        assertThat(ids).containsExactly("FIX-005");
    }

    @Test
    @DisplayName("A4 — q=.* returns zero results (not treated as regex)")
    void a4_regexChars_returnsZero() {
        HttpEntity<?> req = new HttpEntity<>(bearerHeaders(viewerToken));
        ResponseEntity<SearchResponse> res = restTemplate.exchange(
                "/api/products/search?q=.*",
                HttpMethod.GET, req, SearchResponse.class);

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(res.getBody().getTotal()).isEqualTo(0L);
    }

    // ---- A5: category=OFFICE, q=alpha → FIX-007; invalid category → 400 ----

    @Test
    @DisplayName("A5 — OFFICE + alpha returns FIX-007")
    void a5_officeAlpha_returnsFix007() {
        HttpEntity<?> req = new HttpEntity<>(bearerHeaders(viewerToken));
        ResponseEntity<SearchResponse> res = restTemplate.exchange(
                "/api/products/search?q=alpha&category=OFFICE",
                HttpMethod.GET, req, SearchResponse.class);

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        List<String> ids = res.getBody().getItems().stream().map(i -> i.getId()).toList();
        assertThat(ids).containsExactly("FIX-007");
    }

    @Test
    @DisplayName("A5 — invalid category TO returns 400")
    void a5_invalidCategory_returns400() {
        HttpEntity<?> req = new HttpEntity<>(bearerHeaders(viewerToken));
        assertThat(restTemplate.exchange("/api/products/search?category=TO",
                HttpMethod.GET, req, Map.class)
                .getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    // ---- A6: pagination ----

    @Test
    @DisplayName("A6 — page 0 returns FIX-001/002, total=3, totalPages=2")
    void a6_page0() {
        HttpEntity<?> req = new HttpEntity<>(bearerHeaders(viewerToken));
        SearchResponse body = restTemplate.exchange(
                "/api/products/search?q=alpha&category=TOOLS&size=2&page=0",
                HttpMethod.GET, req, SearchResponse.class).getBody();

        assertThat(body.getItems()).hasSize(2);
        assertThat(body.getItems().get(0).getId()).isEqualTo("FIX-001");
        assertThat(body.getItems().get(1).getId()).isEqualTo("FIX-002");
        assertThat(body.getTotal()).isEqualTo(3L);
        assertThat(body.getTotalPages()).isEqualTo(2);
    }

    @Test
    @DisplayName("A6 — page 1 returns FIX-003 only")
    void a6_page1() {
        HttpEntity<?> req = new HttpEntity<>(bearerHeaders(viewerToken));
        SearchResponse body = restTemplate.exchange(
                "/api/products/search?q=alpha&category=TOOLS&size=2&page=1",
                HttpMethod.GET, req, SearchResponse.class).getBody();

        assertThat(body.getItems()).hasSize(1);
        assertThat(body.getItems().get(0).getId()).isEqualTo("FIX-003");
        assertThat(body.getTotal()).isEqualTo(3L);
    }

    @Test
    @DisplayName("A6 — out-of-range page 2 returns empty items, total unchanged")
    void a6_page2_emptyButTotalUnchanged() {
        HttpEntity<?> req = new HttpEntity<>(bearerHeaders(viewerToken));
        SearchResponse body = restTemplate.exchange(
                "/api/products/search?q=alpha&category=TOOLS&size=2&page=2",
                HttpMethod.GET, req, SearchResponse.class).getBody();

        assertThat(body.getItems()).isEmpty();
        assertThat(body.getTotal()).isEqualTo(3L);
    }

    // ---- A7: validation errors ----

    @Test @DisplayName("A7 — negative page returns 400")
    void a7_negativePage() {
        HttpEntity<?> req = new HttpEntity<>(bearerHeaders(viewerToken));
        assertThat(restTemplate.exchange("/api/products/search?page=-1", HttpMethod.GET, req, Map.class)
                .getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test @DisplayName("A7 — page=1001 returns 400")
    void a7_page1001() {
        HttpEntity<?> req = new HttpEntity<>(bearerHeaders(viewerToken));
        assertThat(restTemplate.exchange("/api/products/search?page=1001", HttpMethod.GET, req, Map.class)
                .getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test @DisplayName("A7 — size=0 returns 400")
    void a7_size0() {
        HttpEntity<?> req = new HttpEntity<>(bearerHeaders(viewerToken));
        assertThat(restTemplate.exchange("/api/products/search?size=0", HttpMethod.GET, req, Map.class)
                .getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test @DisplayName("A7 — size=101 returns 400")
    void a7_size101() {
        HttpEntity<?> req = new HttpEntity<>(bearerHeaders(viewerToken));
        assertThat(restTemplate.exchange("/api/products/search?size=101", HttpMethod.GET, req, Map.class)
                .getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test @DisplayName("A7 — q longer than 80 chars returns 400")
    void a7_qOver80() {
        String longQ = "a".repeat(81);
        HttpEntity<?> req = new HttpEntity<>(bearerHeaders(viewerToken));
        assertThat(restTemplate.exchange("/api/products/search?q=" + longQ, HttpMethod.GET, req, Map.class)
                .getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test @DisplayName("A7 — non-numeric size returns 400")
    void a7_nonNumericSize() {
        HttpEntity<?> req = new HttpEntity<>(bearerHeaders(viewerToken));
        assertThat(restTemplate.exchange("/api/products/search?size=abc", HttpMethod.GET, req, Map.class)
                .getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test @DisplayName("A7 — no match returns total=0, totalPages=0")
    void a7_noResults() {
        HttpEntity<?> req = new HttpEntity<>(bearerHeaders(viewerToken));
        SearchResponse body = restTemplate.exchange(
                "/api/products/search?q=zzznomatch",
                HttpMethod.GET, req, SearchResponse.class).getBody();

        assertThat(body.getTotal()).isEqualTo(0L);
        assertThat(body.getTotalPages()).isEqualTo(0);
    }
}
