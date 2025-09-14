package com.example.tasks.apigateway.service;

import com.example.tasks.apigateway.dto.RegistrationRequest;
import com.example.tasks.apigateway.dto.RegistrationResponseDto;
import com.example.tasks.apigateway.dto.UserCredentialsRequestDto;
import com.example.tasks.apigateway.dto.UserRequestDto;
import com.example.tasks.apigateway.dto.UserResponseDto;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.time.LocalDateTime;
import java.util.Set;
import java.util.UUID;

@Service
public class RegistrationService {

	private final WebClient authServiceClient;
	private final WebClient userServiceClient;

	@Value("${gateway.internal.secret}")
	private String internalSecret;

	public RegistrationService(
			WebClient.Builder webClientBuilder,
			@Value("${auth-service.url}") String authServiceUrl,
			@Value("${user-service.url}") String userServiceUrl
	) {
		this.authServiceClient = webClientBuilder.baseUrl(authServiceUrl).build();
		this.userServiceClient = webClientBuilder.baseUrl(userServiceUrl).build();
	}

	public Mono<RegistrationResponseDto> registerUser(RegistrationRequest request) {
		UserCredentialsRequestDto authData = request.getUserCredentialsRequestDto();
		UserRequestDto userData = request.getUserRequestDto();
		userData.setEmail(authData.getEmail());
		UUID userId = UUID.randomUUID();
		return createUserInUserService(userId, userData)
				.flatMap(userResponse -> createCredentialsInAuthService(userId, authData))
				.flatMap(authResponse -> Mono.just(buildSuccessResponse(
						authResponse.getUserId(),
						authResponse.getUsername(),
						authResponse.getEmail(),
						authResponse.getRoles(),
						authResponse.getCreatedAt()
				)))
				.onErrorResume(error -> rollbackUserCreation(userId.toString())
						.then(rollbackAuthCreation(userId.toString()))
						.onErrorResume(rollbackError -> Mono.empty())
						.then(Mono.just(buildErrorResponse(request, error))));
	}

	private RegistrationResponseDto buildSuccessResponse(UUID userId, String username, String email,
														 Set<String> roles, LocalDateTime createdAt) {
		RegistrationResponseDto response = new RegistrationResponseDto();
		response.setUserId(userId);
		response.setUsername(username);
		response.setEmail(email);
		response.setRoles(roles);
		response.setCreatedAt(createdAt);
		response.setSuccess(true);
		response.setMessage("Registration successful");
		return response;
	}

	private RegistrationResponseDto buildErrorResponse(RegistrationRequest request, Throwable error) {
		RegistrationResponseDto response = new RegistrationResponseDto();
		response.setSuccess(false);
		response.setMessage("Registration failed: " + error.getMessage());
		return response;
	}

	private Mono<UserResponseDto> createUserInUserService(UUID userId, UserRequestDto userData) {
		return userServiceClient.post()
				.uri("/userservice/users")
				.contentType(MediaType.APPLICATION_JSON)
				.header("X-User-ID", userId.toString())
				.header("X-Internal-Secret", internalSecret)
				.bodyValue(userData)
				.retrieve()
				.onStatus(HttpStatusCode::isError, response ->
						response.bodyToMono(String.class)
								.flatMap(errorBody ->
										Mono.error(new RuntimeException("User Service error: " + errorBody))
								)
				)
				.bodyToMono(UserResponseDto.class);
	}

	private Mono<RegistrationResponseDto> createCredentialsInAuthService(UUID userId, UserCredentialsRequestDto authData) {
		return authServiceClient.post()
				.uri("/auth/register")
				.contentType(MediaType.APPLICATION_JSON)
				.header("X-User-ID", userId.toString())
				.header("X-Internal-Secret", internalSecret)
				.bodyValue(authData)
				.retrieve()
				.bodyToMono(RegistrationResponseDto.class);
	}

	private Mono<Void> rollbackUserCreation(String userId) {
		return userServiceClient.delete()
				.uri("/userservice/users/" + userId)
				.header("X-User-ID", userId.toString())
				.header("X-Internal-Secret", internalSecret)
				.retrieve()
				.toBodilessEntity()
				.then();
	}

	private Mono<Void> rollbackAuthCreation(String userId) {
		return authServiceClient.delete()
				.uri("/auth/credentials/" + userId)
				.header("X-User-ID", userId)
				.header("X-Internal-Secret", internalSecret)
				.retrieve()
				.toBodilessEntity()
				.then();
	}
}