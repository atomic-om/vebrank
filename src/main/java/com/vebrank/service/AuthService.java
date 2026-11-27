package com.vebrank.service;

import com.vebrank.dto.auth.AuthResponse;
import com.vebrank.dto.auth.LoginRequest;
import com.vebrank.dto.auth.RegisterRequest;
import com.vebrank.entity.User;
import com.vebrank.exception.DuplicateResourceException;
import com.vebrank.repository.UserRepository;
import com.vebrank.security.JwtService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AuthenticationManager authManager;

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        if (userRepository.existsByEmail(request.email())) {
            throw new DuplicateResourceException("Email is already registered");
        }

        User user = User.builder()
                .email(request.email())
                .password(passwordEncoder.encode(request.password()))
                .build();

        userRepository.save(user);

        String token = jwtService.generateToken(user);

        return new AuthResponse(token, user.getEmail());
    }

    public AuthResponse login(LoginRequest request) {
        Authentication authentication = authManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.email(), request.password())
        );

        if (!(authentication.getPrincipal() instanceof User user)) {
            throw new IllegalStateException("Unexpected authentication principal type");
        }

        String token = jwtService.generateToken(user);

        return new AuthResponse(token, user.getEmail());
    }
}
