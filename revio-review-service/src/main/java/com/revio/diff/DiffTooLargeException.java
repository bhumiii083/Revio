package com.revio.diff;

public class DiffTooLargeException extends RuntimeException {
    public DiffTooLargeException(String message) {
        super(message);
    }
}
