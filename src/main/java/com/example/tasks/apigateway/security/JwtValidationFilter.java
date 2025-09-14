package com.example.tasks.apigateway.security;


import org.springframework.cloud.gateway.filter.GatewayFilter;
import org.springframework.cloud.gateway.filter.factory.AbstractGatewayFilterFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.List;

@Component
public class JwtValidationFilter extends AbstractGatewayFilterFactory<JwtValidationFilter.Config> {

	private final JwtUtils jwtUtils;

	private static final List<String> PUBLIC_ENDPOINTS = List.of(
			"/api/auth/login",
			"/api/auth/register"
	);

	public JwtValidationFilter(JwtUtils jwtUtils) {
		super(Config.class);
		this.jwtUtils = jwtUtils;
	}

	@Override
	public GatewayFilter apply(Config config) {
		return (exchange, chain) -> {
			ServerHttpRequest request = exchange.getRequest();
			String path = request.getPath().value();

			if (isPublicEndpoint(path)) {
				return chain.filter(exchange);
			}

			String authHeader = request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
			if (!StringUtils.hasText(authHeader) || !authHeader.startsWith("Bearer ")) {
				return unauthorizedResponse(exchange, "Missing or invalid Authorization header");
			}
			String token = jwtUtils.parseJwt(authHeader);
			try {
				jwtUtils.validateAccessToken(token);
				exchange.getAttributes().put("jwt.userId", jwtUtils.getUserIdFromToken(token));
				exchange.getAttributes().put("jwt.username", jwtUtils.getUsernameFromToken(token));
				exchange.getAttributes().put("jwt.roles", jwtUtils.getRolesFromToken(token));
				exchange.getAttributes().put("jwt.token", token);
				return chain.filter(exchange);
			} catch (Exception e) {
				return unauthorizedResponse(exchange, "Token validation failed: " + e.getMessage());
			}
		};
	}

	private boolean isPublicEndpoint(String path) {
		return PUBLIC_ENDPOINTS.stream().anyMatch(path::startsWith);
	}

	private Mono<Void> unauthorizedResponse(ServerWebExchange exchange, String message) {
		exchange.getResponse().setStatusCode(HttpStatus.UNAUTHORIZED);
		exchange.getResponse().getHeaders().add("Content-Type", "application/json");
		String responseBody = "{\"error\": \"Unauthorized\", \"message\": \"" + message + "\"}";
		byte[] bytes = responseBody.getBytes(java.nio.charset.StandardCharsets.UTF_8);
		return exchange.getResponse().writeWith(
				Mono.just(exchange.getResponse().bufferFactory().wrap(bytes))
		);
	}

	public static class Config {
	}
}
