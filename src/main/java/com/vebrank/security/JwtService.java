package com.vebrank.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.io.DecodingException;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.time.Instant;
import java.util.Date;

@Service
@RequiredArgsConstructor
public class JwtService {

    private static final int MIN_SECRET_KEY_BYTES = 32;

    private final JwtProperties jwtProperties;

    private SecretKey signingKey;

    @PostConstruct
    void init() {
        final byte[] keyBytes;
        try {
            keyBytes = Decoders.BASE64.decode(jwtProperties.secret());
        } catch (DecodingException | IllegalArgumentException ex) {
            throw new IllegalStateException("jwt.secret must be a valid Base64-encoded string", ex);
        }

        if (keyBytes.length < MIN_SECRET_KEY_BYTES) {
            throw new IllegalStateException("jwt.secret must be at least 256 bits (32 bytes) when Base64-decoded");
        }

        this.signingKey = Keys.hmacShaKeyFor(keyBytes);
    }

    public String extractUsername(Claims claims) {
        return claims.getSubject();
    }

    public Claims extractAllClaims(String token) {
        Claims claims = Jwts.parser()
                .verifyWith(signingKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();

        if (claims.getExpiration() == null) {
            throw new JwtException("JWT token is missing expiration claim");
        }

        return claims;
    }

    public String generateToken(UserDetails userDetails) {
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(userDetails.getUsername())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusMillis(jwtProperties.expiration())))
                .signWith(signingKey)
                .compact();
    }

    public boolean isTokenValid(Claims claims, UserDetails userDetails) {
        final String username = claims.getSubject();
        final Date expiration = claims.getExpiration();
        return username != null
                && username.equals(userDetails.getUsername())
                && expiration != null
                && !expiration.toInstant().isBefore(Instant.now());
    }
}
