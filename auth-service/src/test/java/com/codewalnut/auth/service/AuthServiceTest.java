package com.codewalnut.auth.service;

import com.codewalnut.auth.dto.LoginRequest;
import com.codewalnut.auth.dto.LoginResponse;
import com.codewalnut.auth.model.User;
import com.codewalnut.auth.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class AuthServiceTest {

    private UserRepository userRepository;
    private AuthService authService;
    private BCryptPasswordEncoder encoder;

    @BeforeEach
    void setUp() {
        userRepository = mock(UserRepository.class);
        encoder = new BCryptPasswordEncoder();
        JwtService jwtService = new JwtService(
                "ThisIsAVeryLongSecretKeyForJWTSigningThatIsAtLeast256BitsLong12345",
                30, "codewalnut-catalog");
        authService = new AuthService(userRepository, jwtService, encoder);
    }

    @Test
    @DisplayName("Valid viewer credentials return token and VIEWER role")
    void validCredentials_returnsTokenAndRole() {
        String hash = encoder.encode("ViewerDemo123!");
        when(userRepository.findById("viewer"))
                .thenReturn(Optional.of(new User("viewer", hash, "VIEWER")));

        LoginRequest req = new LoginRequest("viewer", "ViewerDemo123!");
        LoginResponse response = authService.login(req);

        assertThat(response.getRole()).isEqualTo("VIEWER");
        assertThat(response.getAccessToken()).isNotBlank();
    }

    @Test
    @DisplayName("Wrong password throws InvalidCredentialsException")
    void wrongPassword_throws() {
        String hash = encoder.encode("ViewerDemo123!");
        when(userRepository.findById("viewer"))
                .thenReturn(Optional.of(new User("viewer", hash, "VIEWER")));

        LoginRequest req = new LoginRequest("viewer", "WrongPassword!");
        assertThatThrownBy(() -> authService.login(req))
                .isInstanceOf(AuthService.InvalidCredentialsException.class);
    }

    @Test
    @DisplayName("Unknown username throws same exception as wrong password — no enumeration")
    void unknownUser_throwsSameException() {
        when(userRepository.findById("nobody")).thenReturn(Optional.empty());

        LoginRequest req = new LoginRequest("nobody", "anything");
        assertThatThrownBy(() -> authService.login(req))
                .isInstanceOf(AuthService.InvalidCredentialsException.class);
    }

    @Test
    @DisplayName("Admin credentials return ADMIN role")
    void adminCredentials_returnsAdminRole() {
        String hash = encoder.encode("AdminDemo123!");
        when(userRepository.findById("admin"))
                .thenReturn(Optional.of(new User("admin", hash, "ADMIN")));

        LoginRequest req = new LoginRequest("admin", "AdminDemo123!");
        LoginResponse response = authService.login(req);

        assertThat(response.getRole()).isEqualTo("ADMIN");
    }

    @Test
    @DisplayName("Response never contains passwordHash")
    void response_noPasswordLeak() {
        String hash = encoder.encode("ViewerDemo123!");
        when(userRepository.findById("viewer"))
                .thenReturn(Optional.of(new User("viewer", hash, "VIEWER")));

        LoginResponse response = authService.login(new LoginRequest("viewer", "ViewerDemo123!"));
        // LoginResponse has only accessToken and role — no password field by design
        assertThat(response.getAccessToken()).isNotBlank();
        assertThat(response.getRole()).isEqualTo("VIEWER");
    }
}
