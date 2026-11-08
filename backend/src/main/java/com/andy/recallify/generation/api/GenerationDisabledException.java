package com.andy.recallify.generation.api;

/** Thrown while the GENERATION_ENABLED kill switch is off. */
public class GenerationDisabledException extends RuntimeException {
    public GenerationDisabledException() {
        super("Generation is temporarily unavailable.");
    }
}
