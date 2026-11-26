package dev.devlks.ledger.service;

import dev.devlks.ledger.dto.AuthRequest;
import dev.devlks.ledger.dto.AuthResponse;
import dev.devlks.ledger.dto.RegisterRequest;
import dev.devlks.ledger.exception.DuplicateResourceException;
import dev.devlks.ledger.model.AppUser;
import dev.devlks.ledger.repository.AppUserRepository;
import dev.devlks.ledger.security.JwtService;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private final AppUserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AuthenticationManager authenticationManager;

    public AuthService(
            AppUserRepository userRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            AuthenticationManager authenticationManager
    ) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.authenticationManager = authenticationManager;
    }

    @Transactional
    public AuthResponse register(RegisterRequest req) {
        String username = req.username().trim().toLowerCase();
        if (userRepository.existsByUsername(username)) {
            throw new DuplicateResourceException("Username already registered: " + username);
        }
        AppUser saved = userRepository.save(AppUser.builder()
                .username(username)
                .passwordHash(passwordEncoder.encode(req.password()))
                .role(req.role())
                .build());
        String token = jwtService.generateToken(saved);
        return new AuthResponse(token, "Bearer", jwtService.getExpirationSeconds(), saved.getUsername(), saved.getRole().name());
    }

    public AuthResponse login(AuthRequest req) {
        String username = req.username().trim().toLowerCase();
        authenticationManager.authenticate(new UsernamePasswordAuthenticationToken(username, req.password()));
        AppUser user = userRepository.findByUsername(username).orElseThrow();
        String token = jwtService.generateToken(user);
        return new AuthResponse(token, "Bearer", jwtService.getExpirationSeconds(), user.getUsername(), user.getRole().name());
    }
}
