package com.andy.recallify.shared.error;

/** Maps to 404. Extends IllegalArgumentException so existing catch sites and tests keep working. */
public class NotFoundException extends IllegalArgumentException {
    public NotFoundException(String message) {
        super(message);
    }
}
