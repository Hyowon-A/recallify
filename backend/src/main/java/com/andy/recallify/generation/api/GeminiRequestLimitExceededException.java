package com.andy.recallify.generation.api;

public class GeminiRequestLimitExceededException extends RuntimeException {
    public GeminiRequestLimitExceededException() {
        super("Monthly generation limit reached.");
    }
}
