package com.example.tasks.apigateway.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;
import reactor.util.retry.Retry;

import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

@Service
public class DeletionService {
	private final WebClient authServiceClient;
	private final WebClient userServiceClient;

	@Value("${gateway.internal.secret}")
	private String internalSecret;

	public DeletionService(
			WebClient.Builder webClientBuilder,
			@Value("${auth-service.url}") String authServiceUrl,
			@Value("${user-service.url}") String userServiceUrl
	) {
		this.authServiceClient = webClientBuilder.baseUrl(authServiceUrl).build();
		this.userServiceClient = webClientBuilder.baseUrl(userServiceUrl).build();
	}

	public Mono<Void> deleteUser(UUID userId, String currentUserId, String currentUserRoles) {
		return validateAuthorization(userId, currentUserId, currentUserRoles)
				.then(performCoordinatedDeletion(userId, currentUserRoles))
				.onErrorMap(throwable -> new ResponseStatusException(
						HttpStatus.INTERNAL_SERVER_ERROR,
						"User deletion failed: " + throwable.getMessage()
				));
	}

	private Mono<Void> validateAuthorization(UUID userId, String currentUserId, String currentUserRoles) {
		return Mono.fromRunnable(() -> {
			try {
				UUID currentUserUUID = UUID.fromString(currentUserId);
				boolean isAdmin = currentUserRoles != null && currentUserRoles.contains("ROLE_ADMIN");
				if (!isAdmin && !userId.equals(currentUserUUID)) {
					throw new ResponseStatusException(
							HttpStatus.FORBIDDEN,
							"Not authorized to delete this user"
					);
				}
			} catch (IllegalArgumentException e) {
				throw new ResponseStatusException(
						HttpStatus.BAD_REQUEST,
						"Invalid user ID format"
				);
			}
		});
	}

	private Mono<Void> performCoordinatedDeletion(UUID userId, String currentUserRoles) {
		AtomicBoolean authServiceDeleted = new AtomicBoolean(false);
		AtomicBoolean userServiceDeleted = new AtomicBoolean(false);
		return deleteFromUserService(userId, currentUserRoles)
				.doOnSuccess(v -> {
					userServiceDeleted.set(true);
				})
				.then(deleteFromAuthService(userId, currentUserRoles))
				.doOnSuccess(v -> {
					authServiceDeleted.set(true);
				})
				.then()
				.onErrorResume(throwable -> rollbackOperations(userId, userServiceDeleted.get(), authServiceDeleted.get())
						.then(Mono.error(throwable)));
	}

	private Mono<Void> deleteFromAuthService(UUID userId, String currentUserRoles) {
		return authServiceClient.delete()
				.uri("/auth/delete/{userId}", userId)
				.header("X-Internal-Secret", internalSecret)
				.header("X-User-ID", userId.toString())
				.header("X-User-Roles", currentUserRoles)
				.retrieve()
				.onStatus(HttpStatusCode::isError, response ->
						response.bodyToMono(String.class)
								.flatMap(errorBody -> Mono.error(new ResponseStatusException(
										response.statusCode(),
										"Auth service deletion failed: " + errorBody
								)))
				)
				.bodyToMono(Void.class)
				.timeout(Duration.ofSeconds(10))
				.retryWhen(Retry.fixedDelay(2, Duration.ofSeconds(1))
						.onRetryExhaustedThrow((retryBackoffSpec, retrySignal) -> {
							System.err.println("Auth service deletion failed for user " + userId +
									" after " + retrySignal.totalRetries() + " attempts: " +
									retrySignal.failure().getMessage());
							return retrySignal.failure();
						})
				);
	}

	private Mono<Void> deleteFromUserService(UUID userId, String currentUserRoles) {
		return userServiceClient.delete()
				.uri("/userservice/users/{userId}", userId)
				.header("X-Internal-Secret", internalSecret)
				.header("X-User-ID", userId.toString())
				.header("X-User-Roles", currentUserRoles)
				.retrieve()
				.onStatus(HttpStatusCode::isError, response ->
						response.bodyToMono(String.class)
								.flatMap(errorBody -> Mono.error(new ResponseStatusException(
										response.statusCode(),
										"User service deletion failed: " + errorBody
								)))
				)
				.bodyToMono(Void.class)
				.timeout(Duration.ofSeconds(10))
				.retryWhen(Retry.fixedDelay(2, Duration.ofSeconds(1))
						.onRetryExhaustedThrow((retryBackoffSpec, retrySignal) -> {
							System.err.println("User service deletion failed for user " + userId +
									" after " + retrySignal.totalRetries() + " attempts: " +
									retrySignal.failure().getMessage());
							return retrySignal.failure();
						})
				);
	}

	private Mono<Void> rollbackOperations(UUID userId, boolean authServiceSucceeded, boolean userServiceSucceeded) {
		if (userServiceSucceeded && !authServiceSucceeded) {
			return rollbackUserServiceDeletion(userId)
					.onErrorResume(rollbackError -> {
						String errorMessage = "CRITICAL: Partial deletion occurred and rollback failed. " +
								"User data deleted but credentials remain for user: " + userId;
						return Mono.error(new ResponseStatusException(
								HttpStatus.INTERNAL_SERVER_ERROR,
								errorMessage
						));
					});
		}
		if (!userServiceSucceeded && authServiceSucceeded) {
			return rollbackAuthServiceDeletion(userId)
					.onErrorResume(rollbackError -> {
						String warningMessage = "Partial deletion: Credentials deleted but user data remains for user: " + userId;
						return Mono.error(new ResponseStatusException(
								HttpStatus.INTERNAL_SERVER_ERROR,
								warningMessage
						));
					});
		}
		return Mono.empty();
	}

	private Mono<Void> rollbackAuthServiceDeletion(UUID userId) {
		System.out.println("Attempting to rollback auth service deletion for user: " + userId);
		return Mono.empty();
	}
	private Mono<Void> rollbackUserServiceDeletion(UUID userId) {
		System.out.println("Attempting to rollback user service deletion for user: " + userId);
		return Mono.empty();
	}
}
