package com.andy.recallify.content.dto;

public record ReviewRequest(int grade) {
    public ReviewRequest {
        if (grade < 1 || grade > 4) throw new IllegalArgumentException("Grade must be between 1 and 4.");
    }
}
