package com.andy.recallify.identity.dto;

public record ResetPasswordRequest(String email, String code, String newPassword) {
}
