package com.andy.recallify.identity.dto;

public record UpdateUserRequest(String name, String email, String currentPassword, String newPassword) {
}
