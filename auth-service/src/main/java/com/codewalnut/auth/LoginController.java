package com.codewalnut.auth;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@Slf4j
@RestController
@RequestMapping("/api/auth")
public class LoginController {

    private final UserRepository users;
    private final PasswordEncoder passwords;
    private final TokenService tokens;

    public LoginController(UserRepository users, PasswordEncoder passwords, TokenService tokens) {
        this.users = users;
        this.passwords = passwords;
        this.tokens = tokens;
    }

    public record LoginRequest(@NotBlank String username, @NotBlank String password) {}
    public record LoginResponse(String accessToken, String role) {}

    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest request) {
        log.info("Login attempt for user '{}'", request.username());
        // Same generic exception for both unknown user and wrong password — no enumeration leakage
        UserAccount account = users.findById(request.username())
                .orElseThrow(() -> {
                    log.warn("Login failed — user '{}' not found", request.username());
                    return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid credentials");
                });
        if (!passwords.matches(request.password(), account.passwordHash())) {
            log.warn("Login failed — wrong password for user '{}'", request.username());
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid credentials");
        }
        log.info("Login successful for user '{}' with role '{}'", account.username(), account.role());
        return new LoginResponse(tokens.issue(account), account.role());
    }
}
