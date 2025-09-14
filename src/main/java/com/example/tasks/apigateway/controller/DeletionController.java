package com.example.tasks.apigateway.controller;

import com.example.tasks.apigateway.service.DeletionService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;

import java.util.UUID;

@RestController
@RequestMapping("/users/delete")
public class DeletionController {

	private final DeletionService deletionService;

	public DeletionController(DeletionService deletionService) {
		this.deletionService = deletionService;
	}

	@DeleteMapping("/{userId}")
	public Mono<ResponseEntity<String>> deleteUser(@PathVariable UUID userId, @RequestHeader("X-User-ID") String currentUserId, @RequestHeader("X-User-Roles") String currentUserRoles) {
		return deletionService.deleteUser(userId, currentUserId, currentUserRoles)
				.then(Mono.just(ResponseEntity.ok().body("User deleted successfully")))
				.onErrorResume(error -> {
					if (error instanceof ResponseStatusException) {
						ResponseStatusException rse = (ResponseStatusException) error;
						return Mono.just(ResponseEntity.status(rse.getStatusCode())
								.body(rse.getReason()));
					}
					return Mono.just(ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
							.body("Internal server error: " + error.getMessage()));
				});
	}
}
