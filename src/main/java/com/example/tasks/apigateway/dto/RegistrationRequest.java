package com.example.tasks.apigateway.dto;

import lombok.Builder;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter

public class RegistrationRequest {
	private UserCredentialsRequestDto userCredentialsRequestDto;
	private UserRequestDto userRequestDto;
}
