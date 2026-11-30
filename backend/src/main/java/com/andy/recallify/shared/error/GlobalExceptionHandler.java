package com.andy.recallify.shared.error;

import com.andy.recallify.generation.api.GeminiRequestLimitExceededException;
import com.andy.recallify.generation.api.GenerationDisabledException;
import com.andy.recallify.generation.api.GenerationFailedException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/** One error shape for every route: RFC 7807 ProblemDetail. Unexpected errors never leak their message. */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(NotFoundException.class)
    ResponseEntity<ProblemDetail> notFound(NotFoundException e) {
        return problem(HttpStatus.NOT_FOUND, e.getMessage());
    }

    @ExceptionHandler(GeminiRequestLimitExceededException.class)
    ResponseEntity<ProblemDetail> quota(GeminiRequestLimitExceededException e) {
        return problem(HttpStatus.TOO_MANY_REQUESTS, "Monthly generation limit reached");
    }

    @ExceptionHandler(GenerationDisabledException.class)
    ResponseEntity<ProblemDetail> generationDisabled(GenerationDisabledException e) {
        return problem(HttpStatus.SERVICE_UNAVAILABLE, "Generation is temporarily unavailable");
    }

    @ExceptionHandler(GenerationFailedException.class)
    ResponseEntity<ProblemDetail> generationFailed(GenerationFailedException e) {
        log.warn("Generation failed ({}): {}", e.kind(), e.getMessage());
        return switch (e.kind()) {
            case TIMEOUT -> problem(HttpStatus.GATEWAY_TIMEOUT, "The AI provider took too long. Please try again.");
            case INVALID_OUTPUT -> problem(HttpStatus.BAD_GATEWAY, "The AI provider returned an unusable result. Please try again.");
            case PROVIDER_ERROR -> problem(HttpStatus.BAD_GATEWAY, "The AI provider is unavailable. Please try again later.");
        };
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<ProblemDetail> badRequest(IllegalArgumentException e) {
        return problem(HttpStatus.BAD_REQUEST, e.getMessage());
    }

    @ExceptionHandler(SecurityException.class)
    ResponseEntity<ProblemDetail> forbidden(SecurityException e) {
        return problem(HttpStatus.FORBIDDEN, "Forbidden");
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ProblemDetail> unexpected(Exception e) {
        log.error("Unhandled exception", e);
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, "Something went wrong");
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException e,
            org.springframework.http.HttpHeaders headers, org.springframework.http.HttpStatusCode status,
            org.springframework.web.context.request.WebRequest request) {
        String detail = e.getBindingResult().getFieldErrors().stream()
                .map(f -> f.getDefaultMessage()).findFirst().orElse("Invalid request");
        return ResponseEntity.badRequest().body(ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, detail));
    }

    private static ResponseEntity<ProblemDetail> problem(HttpStatus status, String detail) {
        return ResponseEntity.status(status).body(ProblemDetail.forStatusAndDetail(status, detail));
    }
}
