package com.vebrank.dto.auth;

public record AuthResponse(
        String token,
        String email
) {}
