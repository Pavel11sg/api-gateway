package com.example.tasks.apigateway.config;

import com.example.tasks.apigateway.security.HeaderEnrichmentFilter;
import com.example.tasks.apigateway.security.JwtValidationFilter;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class GatewayConfig {
	private final JwtValidationFilter jwtValidationFilter;
	private final HeaderEnrichmentFilter headerEnrichmentFilter;

	public GatewayConfig(JwtValidationFilter jwtValidationFilter,
						 HeaderEnrichmentFilter headerEnrichmentFilter) {
		this.jwtValidationFilter = jwtValidationFilter;
		this.headerEnrichmentFilter = headerEnrichmentFilter;
	}

	@Bean
	public RouteLocator customRouteLocator(RouteLocatorBuilder builder) {
		return builder.routes()
				.route("auth-public-route", r -> r
						.path("/api/auth/login")
						.filters(f -> f
								.rewritePath("/api/auth/(?<segment>.*)", "/auth/${segment}")
								.filter(headerEnrichmentFilter.apply(new HeaderEnrichmentFilter.Config()))
						)
						.uri("http://localhost:8081"))
				.route("auth-logout-route", r -> r
						.path("/api/auth/logout")
						.filters(f -> f
								.rewritePath("/api/auth/(?<segment>.*)", "/auth/${segment}")
								.filter(headerEnrichmentFilter.apply(new HeaderEnrichmentFilter.Config()))
						)
						.uri("http://localhost:8081"))
				.route("auth-validateToken-route", r -> r
						.path("/api/auth/validate")
						.filters(f -> f
								.rewritePath("/api/auth/(?<segment>.*)", "/auth/${segment}")
								.filter(headerEnrichmentFilter.apply(new HeaderEnrichmentFilter.Config()))
						)
						.uri("http://localhost:8081"))
				.route("auth-refreshToken-route", r -> r
						.path("/api/auth/refresh")
						.filters(f -> f
								.rewritePath("/api/auth/(?<segment>.*)", "/auth/${segment}")
								.filter(headerEnrichmentFilter.apply(new HeaderEnrichmentFilter.Config()))
						)
						.uri("http://localhost:8081"))
				.route("user-service-route", r -> r
						.path("/api/users", "/api/users/**")
						.and().method("GET")
						.filters(f -> f
								.rewritePath("/api/users$", "/userservice/users")
								.rewritePath("/api/users/(?<segment>.*)", "/userservice/users/${segment}")
								.filter(jwtValidationFilter.apply(new JwtValidationFilter.Config()))
								.filter(headerEnrichmentFilter.apply(new HeaderEnrichmentFilter.Config()))
						)
						.uri("http://localhost:8082"))
				.route("delete-user-route", r -> r
						.path("/api/users/delete/**")
						.and().method("DELETE")
						.filters(f -> f
								.rewritePath("/api/users/delete/(?<segment>.*)", "/users/delete/${segment}")
								.filter(jwtValidationFilter.apply(new JwtValidationFilter.Config()))
								.filter(headerEnrichmentFilter.apply(new HeaderEnrichmentFilter.Config()))
						)
						.uri("http://localhost:8080"))
				.build();
	}
}
