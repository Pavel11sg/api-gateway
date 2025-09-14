package com.example.tasks.apigateway.controller;

import com.example.tasks.apigateway.dto.RegistrationRequest;
import com.example.tasks.apigateway.dto.RegistrationResponseDto;
import com.example.tasks.apigateway.service.RegistrationService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

@RestController
@RequestMapping("/api/auth")
public class RegistrationController {

	private final RegistrationService registrationService;

	public RegistrationController(RegistrationService registrationService) {
		this.registrationService = registrationService;
	}

	@PostMapping("/register")
	public Mono<ResponseEntity<RegistrationResponseDto>> register(
			@Valid @RequestBody RegistrationRequest request) {

		return registrationService.registerUser(request)
				.map(response -> ResponseEntity.status(HttpStatus.CREATED).body(response))
				.onErrorResume(error -> {
					RegistrationResponseDto errorResponse = new RegistrationResponseDto();
					errorResponse.setSuccess(false);
					errorResponse.setMessage("Registration failed: " + error.getMessage());

					return Mono.just(ResponseEntity.status(HttpStatus.BAD_REQUEST).body(errorResponse));
				});
	}
}
