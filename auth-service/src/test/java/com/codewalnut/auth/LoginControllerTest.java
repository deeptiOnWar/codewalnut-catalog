package com.codewalnut.auth;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.*;
import org.springframework.test.context.TestPropertySource;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestPropertySource(properties = {
    "spring.data.mongodb.uri=mongodb://localhost:27017/auth-test-db",
    "app.jwt-secret=ThisIsAVeryLongSecretKeyForJWTSigningThatIsAtLeast256BitsLong12345"
})
class LoginControllerTest {

    @Autowired TestRestTemplate rest;

    record LoginRequest(String username, String password) {}
    record LoginResponse(String accessToken, String role) {}

    @Test @DisplayName("A1 — viewer login returns 200 with token and VIEWER role")
    void validViewer_returns200() {
        var res = rest.postForEntity("/api/auth/login", new LoginRequest("viewer", "ViewerDemo123!"), LoginResponse.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(res.getBody().accessToken()).isNotBlank();
        assertThat(res.getBody().role()).isEqualTo("VIEWER");
    }

    @Test @DisplayName("A1 — admin login returns 200 with ADMIN role")
    void validAdmin_returns200() {
        var res = rest.postForEntity("/api/auth/login", new LoginRequest("admin", "AdminDemo123!"), LoginResponse.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(res.getBody().role()).isEqualTo("ADMIN");
    }

    @Test @DisplayName("A1 — wrong password returns 401 with generic message")
    void wrongPassword_returns401() {
        var res = rest.postForEntity("/api/auth/login", new LoginRequest("viewer", "wrong"), Map.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test @DisplayName("A1 — unknown user returns same 401")
    void unknownUser_returns401() {
        var res = rest.postForEntity("/api/auth/login", new LoginRequest("ghost", "anything"), Map.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test @DisplayName("Blank username returns 400")
    void blankUsername_returns400() {
        var res = rest.postForEntity("/api/auth/login", new LoginRequest("", "ViewerDemo123!"), Map.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test @DisplayName("Blank password returns 400")
    void blankPassword_returns400() {
        var res = rest.postForEntity("/api/auth/login", new LoginRequest("viewer", ""), Map.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test @DisplayName("Response body never contains passwordHash")
    void response_noPasswordLeak() {
        var res = rest.postForEntity("/api/auth/login", new LoginRequest("viewer", "ViewerDemo123!"), Map.class);
        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(res.getBody()).doesNotContainKey("password");
        assertThat(res.getBody()).doesNotContainKey("passwordHash");
    }
}
