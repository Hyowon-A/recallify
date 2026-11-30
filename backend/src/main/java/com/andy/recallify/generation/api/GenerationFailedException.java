package com.andy.recallify.generation.api;

/** The AI provider could not produce a usable result. The kind decides the HTTP status; the message is for logs only. */
public class GenerationFailedException extends RuntimeException {
    public enum Kind { TIMEOUT, INVALID_OUTPUT, PROVIDER_ERROR }

    private final Kind kind;

    public GenerationFailedException(Kind kind, String message) {
        super(message);
        this.kind = kind;
    }

    public Kind kind() {
        return kind;
    }
}
