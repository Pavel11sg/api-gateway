package com.example.tasks.apigateway.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jws;
import io.jsonwebtoken.JwtParser;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

@Service
@Slf4j
public class TokenBlacklistAndStorageService {

	private final RedisTemplate<String, Object> redisTemplate;
	@Value("${jwt.secret}")
	private String secret;
	@Value("${jwt.blacklist.prefix}")
	private String blacklistPrefix;
	@Value("${jwt.refresh.prefix}")
	private String refreshPrefix;

	public TokenBlacklistAndStorageService(RedisTemplate<String, Object> redisTemplate) {
		this.redisTemplate = redisTemplate;
	}

	public boolean isAccessTokenRevoked(String token) {
		try {
			String jti = extractJtiFromToken(token);
			String key = blacklistPrefix + jti;
			return Boolean.TRUE.equals(redisTemplate.hasKey(key));
		} catch (Exception e) {
			log.error("Redis check failed", e);
			return false;
		}
	}

	public String extractJtiFromToken(String token) {
		SecretKey key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
		Claims claims = Jwts.parser()
				.verifyWith(key)
				.build()
				.parseSignedClaims(token)
				.getPayload();
		return claims.getId();
	}
}
