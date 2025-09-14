package com.example.tasks.apigateway.security;

import com.example.tasks.apigateway.exception.InvalidTokenException;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Component
@Slf4j
public class JwtUtils {
	private final TokenBlacklistAndStorageService blacklistAndStorageService;
	private final SecretKey signingKey;

	public JwtUtils(TokenBlacklistAndStorageService blacklistAndStorageService, @Value("${jwt.secret}") String secret) {
		this.blacklistAndStorageService = blacklistAndStorageService;
		this.signingKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
	}

	@Value("${jwt.access.expirationMs}")
	private long accessTokenExpirationMs;

	@Value("${jwt.refresh.expirationMs}")
	private long refreshTokenExpirationMs;

	public UUID getUserIdFromToken(String token) {
		Claims claims = Jwts.parser()
				.verifyWith(getSigningKey())
				.build()
				.parseSignedClaims(token)
				.getPayload();
		return UUID.fromString(claims.get("userId", String.class));
	}

	public String getUsernameFromToken(String token) {
		Claims claims = Jwts.parser()
				.verifyWith(getSigningKey())
				.build()
				.parseSignedClaims(token)
				.getPayload();
		return claims.getSubject();
	}

	public List<String> getRolesFromToken(String token) {
		Claims claims = Jwts.parser()
				.verifyWith(getSigningKey())
				.build()
				.parseSignedClaims(token)
				.getPayload();
		return claims.get("roles", List.class);
	}

	public boolean validateAccessToken(String token) {
		if (token == null || token.isBlank()) {
			throw new InvalidTokenException("Token cannot be empty");
		}
		if (isTokenExpired(token)) {
			throw new InvalidTokenException("Token expired");
		}
		if (blacklistAndStorageService.isAccessTokenRevoked(token)) {
			throw new InvalidTokenException("Token revoked");
		}
		try {
			Jwts.parser()
					.verifyWith(getSigningKey())
					.build()
					.parseSignedClaims(token);
			return true;
		} catch (ExpiredJwtException e) {
			throw new InvalidTokenException("Token expired");
		} catch (JwtException | IllegalArgumentException e) {
			throw new InvalidTokenException("Invalid token");
		}
	}

	public boolean isTokenExpired(String token) {
		try {
			Claims claims = Jwts.parser()
					.verifyWith(getSigningKey())
					.build()
					.parseSignedClaims(token)
					.getPayload();
			return claims.getExpiration().toInstant().isBefore(Instant.now());
		} catch (ExpiredJwtException e) {
			return true;
		} catch (JwtException e) {
			throw new InvalidTokenException("Invalid token");
		}
	}

	public String parseJwt(String authHeader) {
		if (!StringUtils.hasText(authHeader) || !authHeader.startsWith("Bearer ")) {
			throw new InvalidTokenException("Missing or invalid Authorization header");
		}
		return authHeader.substring(7);
	}
	public record TokenData(UUID userId, String username, List<String> roles) {}

	public SecretKey getSigningKey() {
		return signingKey;
	}
}