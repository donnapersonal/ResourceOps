package com.resourceops.auth.jwt;

import com.resourceops.user.entity.UserAccount;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;

@Service
public class JwtService {

    private final String issuer;
    private final String secret;
    private final long expirationMinutes;

    public JwtService(
            @Value("${resourceops.jwt.issuer}") String issuer,
            @Value("${resourceops.jwt.secret}") String secret,
            @Value("${resourceops.jwt.expiration-minutes}") long expirationMinutes
    ) {
        this.issuer = issuer;
        this.secret = secret;
        this.expirationMinutes = expirationMinutes;
    }

    public TokenIssue issue(UserAccount user) {
        Instant issuedAt = Instant.now();
        Instant expiresAt = issuedAt.plus(expirationMinutes, ChronoUnit.MINUTES);
        String token = Jwts.builder()
                .issuer(issuer)
                .subject(user.getEmail())
                .claim("uid", user.getId())
                .claim("role", user.getRole().name())
                .claim("teamId", user.getTeam() == null ? null : user.getTeam().getId())
                .issuedAt(Date.from(issuedAt))
                .expiration(Date.from(expiresAt))
                .signWith(signingKey())
                .compact();
        return new TokenIssue(token, expiresAt);
    }

    public String subject(String token) {
        return claims(token).getSubject();
    }

    public boolean isValid(String token) {
        claims(token);
        return true;
    }

    private Claims claims(String token) {
        return Jwts.parser()
                .verifyWith(signingKey())
                .requireIssuer(issuer)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    private SecretKey signingKey() {
        return Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    public record TokenIssue(String token, Instant expiresAt) {
    }
}
