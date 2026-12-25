package ru.berezhnoy.taskmanager.security;

import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.time.Instant;
import java.util.Date;
import java.util.Locale;

@Service
public class JwtService {

    private static final int MIN_KEY_BYTES = 32;

    private final JwtProperties properties;
    private final SecretKey key;

    public JwtService(JwtProperties properties) {
        this.properties = properties;
        this.key = Keys.hmacShaKeyFor(decodeSecret(properties.secret()));
    }

    public String generateToken(String username) {
        Instant now = Instant.now();
        Instant expiresAt = now.plusMillis(properties.expirationMs());
        return Jwts.builder()
                .subject(username)
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiresAt))
                .signWith(key)
                .compact();
    }

    public String extractUsername(String token) {
        return Jwts.parser()
                .verifyWith(key)
                .build()
                .parseSignedClaims(token)
                .getPayload()
                .getSubject();
    }

    public boolean isValid(String token) {
        try {
            extractUsername(token);
            return true;
        } catch (JwtException | IllegalArgumentException ex) {
            return false;
        }
    }

    static byte[] decodeSecret(String secret) {
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException("JWT_SECRET is missing");
        }
        String normalized = secret.trim();
        String lowered = normalized.toLowerCase(Locale.ROOT);
        if (lowered.contains("replace-with") || lowered.contains("change-me") || lowered.contains("changeme")) {
            throw new IllegalStateException("JWT_SECRET placeholder must be replaced with a Base64-encoded key");
        }
        byte[] decoded;
        try {
            decoded = Decoders.BASE64.decode(normalized);
        } catch (RuntimeException ex) {
            throw new IllegalStateException("JWT_SECRET must be a Base64-encoded key of at least 32 bytes", ex);
        }
        if (decoded.length < MIN_KEY_BYTES) {
            throw new IllegalStateException("JWT_SECRET must decode to at least 32 bytes");
        }
        return decoded;
    }
}
