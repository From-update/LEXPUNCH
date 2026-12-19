package com.lexiontech.lexpunch.security;

import com.lexiontech.lexpunch.config.AppProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class JwtService {

    private final SecretKey signingKey;
    private final long accessExpirySeconds;

    public JwtService(AppProperties properties) {
        try {
            byte[] keyBytes = properties.jwt().secret().getBytes(StandardCharsets.UTF_8);
            if (keyBytes.length < 32) {
                keyBytes = MessageDigest.getInstance("SHA-256").digest(keyBytes);
            }
            this.signingKey = Keys.hmacShaKeyFor(keyBytes);
            this.accessExpirySeconds = properties.jwt().accessExpirySeconds();
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to initialize JWT signing key", ex);
        }
    }

    public String generateAccessToken(
        UUID userId,
        UUID companyId,
        UUID employeeId,
        String email,
        boolean platformAdmin,
        Set<String> roles,
        Set<String> permissions
    ) {
        Instant now = Instant.now();
        Instant exp = now.plusSeconds(accessExpirySeconds);

        var builder = Jwts.builder()
            .subject(userId.toString())
            .claim("email", email)
            .claim("platformAdmin", platformAdmin)
            .claim("roles", List.copyOf(roles))
            .claim("permissions", List.copyOf(permissions))
            .issuedAt(Date.from(now))
            .expiration(Date.from(exp));

        if (companyId != null) {
            builder.claim("companyId", companyId.toString());
        }
        if (employeeId != null) {
            builder.claim("employeeId", employeeId.toString());
        }

        return builder.signWith(signingKey).compact();
    }

    public Claims parseAndValidate(String token) {
        return Jwts.parser()
            .verifyWith(signingKey)
            .build()
            .parseSignedClaims(token)
            .getPayload();
    }

    public long getAccessExpirySeconds() {
        return accessExpirySeconds;
    }
}
