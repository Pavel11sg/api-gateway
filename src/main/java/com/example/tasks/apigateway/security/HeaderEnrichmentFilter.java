package com.example.tasks.apigateway.security;


import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.GatewayFilter;
import org.springframework.cloud.gateway.filter.factory.AbstractGatewayFilterFactory;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;

import java.util.List;
import java.util.UUID;

@Component
public class HeaderEnrichmentFilter extends AbstractGatewayFilterFactory<HeaderEnrichmentFilter.Config> {

	@Value("${gateway.internal.secret}")
	private String internalSecret;

	public HeaderEnrichmentFilter() {
		super(Config.class);
	}

	@Override
	public GatewayFilter apply(Config config) {
		return (exchange, chain) -> {
			ServerHttpRequest request = exchange.getRequest();

			boolean hasUserHeaders = request.getHeaders().containsKey("X-User-ID")
					&& request.getHeaders().containsKey("X-User-Roles");

			if (hasUserHeaders) {
				ServerHttpRequest modifiedRequest = request.mutate()
						.header("X-Internal-Secret", internalSecret)
						.build();
				return chain.filter(exchange.mutate().request(modifiedRequest).build());
			}

			if (hasJwtData(exchange)) {
				ServerHttpRequest modifiedRequest = enrichRequestWithJwtData(exchange);
				return chain.filter(exchange.mutate().request(modifiedRequest).build());
			}

			ServerHttpRequest modifiedRequest = request.mutate()
					.header("X-Internal-Secret", internalSecret)
					.build();
			return chain.filter(exchange.mutate().request(modifiedRequest).build());
		};
	}

	private boolean hasJwtData(ServerWebExchange exchange) {
		return exchange.getAttributes().containsKey("jwt.userId");
	}

	private ServerHttpRequest enrichRequestWithJwtData(ServerWebExchange exchange) {
		UUID userId = (UUID) exchange.getAttributes().get("jwt.userId");
		String username = (String) exchange.getAttributes().get("jwt.username");
		List<String> roles = (List<String>) exchange.getAttributes().get("jwt.roles");

		return exchange.getRequest().mutate()
				.header("X-User-ID", userId.toString())
				.header("X-User-Name", username)
				.header("X-User-Roles", String.join(",", roles))
				.header("X-Internal-Secret", internalSecret)
				.build();
	}

	public static class Config {
	}
}