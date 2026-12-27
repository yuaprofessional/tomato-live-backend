package com.tomato.live.auth;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

@Service
public class JwtService {
    private final SecretKey key;
    public JwtService(@Value("${app.jwt-secret}") String secret) {
        byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < 32) throw new IllegalArgumentException("JWT_SECRET must contain at least 32 bytes");
        this.key = Keys.hmacShaKeyFor(bytes);
    }
    public String issue(UUID id, String role) {
        Instant now = Instant.now();
        return Jwts.builder().subject(id.toString()).claim("role", role).issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(60L * 60 * 24 * 7))).signWith(key).compact();
    }
    public ActorPrincipal verify(String token) {
        var claims = Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
        return new ActorPrincipal(UUID.fromString(claims.getSubject()), claims.get("role", String.class));
    }
}
