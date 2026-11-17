package com.andy.recallify.identity.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank(message = "Name is required.") @Size(max = 100, message = "Name is too long.") String name,
        @NotBlank(message = "Email is required.") @Email(message = "Email is not valid.") @Size(max = 254, message = "Email is too long.") String email,
        @NotBlank(message = "Password is required.") @Size(max = 72, message = "Password is too long.") String password) {
}
