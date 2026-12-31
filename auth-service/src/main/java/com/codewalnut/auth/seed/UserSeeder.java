package com.codewalnut.auth.seed;

import com.codewalnut.auth.model.User;
import com.codewalnut.auth.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class UserSeeder implements ApplicationRunner {

    private final UserRepository userRepository;
    private final BCryptPasswordEncoder passwordEncoder;

    @Override
    public void run(ApplicationArguments args) {
        seedUser("viewer", "ViewerDemo123!", "VIEWER");
        seedUser("admin",  "AdminDemo123!",  "ADMIN");
    }

    private void seedUser(String username, String password, String role) {
        if (userRepository.existsById(username)) {
            return;
        }
        String hash = passwordEncoder.encode(password);
        userRepository.save(new User(username, hash, role));
        log.info("Seeded user: {}", username);
    }
}
