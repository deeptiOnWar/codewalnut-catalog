package com.codewalnut.auth.controller;

import com.codewalnut.auth.dto.LoginRequest;
import com.codewalnut.auth.dto.LoginResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.TestPropertySource;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestPropertySource(properties = "spring.data.mongodb.uri=mongodb://localhost:27017/auth-test-db")
class AuthControllerTest {

    @Autowired
    private TestRestTemplate restTemplate;

    @Test
    @DisplayName("A1 — viewer login returns 200 with token and VIEWER role")
    void validViewer_returns200() {
        ResponseEntity<LoginResponse> res = restTemplate.postForEntity(
                "/api/auth/login", new LoginRequest("viewer", "ViewerDemo123!"), LoginResponse.class);

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(res.getBody().getAccessToken()).isNotBlank();
        assertThat(res.getBody().getRole()).isEqualTo("VIEWER");
    }

    @Test
    @DisplayName("A1 — admin login returns 200 with token and ADMIN role")
    void validAdmin_returns200() {
        ResponseEntity<LoginResponse> res = restTemplate.postForEntity(
                "/api/auth/login", new LoginRequest("admin", "AdminDemo123!"), LoginResponse.class);

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(res.getBody().getRole()).isEqualTo("ADMIN");
    }

    @Test
    @DisplayName("A1 — wrong password returns 401 with generic message")
    void wrongPassword_returns401() {
        ResponseEntity<Map> res = restTemplate.postForEntity(
                "/api/auth/login", new LoginRequest("viewer", "wrong"), Map.class);

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(res.getBody().get("error")).isEqualTo("Invalid credentials");
    }

    @Test
    @DisplayName("A1 — unknown user returns same 401 as wrong password")
    void unknownUser_returns401() {
        ResponseEntity<Map> res = restTemplate.postForEntity(
                "/api/auth/login", new LoginRequest("ghost", "anything"), Map.class);

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(res.getBody().get("error")).isEqualTo("Invalid credentials");
    }

    @Test
    @DisplayName("Blank username returns 400")
    void blankUsername_returns400() {
        ResponseEntity<Map> res = restTemplate.postForEntity(
                "/api/auth/login", new LoginRequest("", "ViewerDemo123!"), Map.class);

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    @DisplayName("Blank password returns 400")
    void blankPassword_returns400() {
        ResponseEntity<Map> res = restTemplate.postForEntity(
                "/api/auth/login", new LoginRequest("viewer", ""), Map.class);

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    @DisplayName("Response body never contains password or passwordHash")
    void response_noPasswordLeak() {
        ResponseEntity<Map> res = restTemplate.postForEntity(
                "/api/auth/login", new LoginRequest("viewer", "ViewerDemo123!"), Map.class);

        assertThat(res.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(res.getBody()).doesNotContainKey("password");
        assertThat(res.getBody()).doesNotContainKey("passwordHash");
    }
}
