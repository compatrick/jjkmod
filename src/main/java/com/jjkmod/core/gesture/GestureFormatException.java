package com.jjkmod.core.gesture;

/** Thrown when gesture JSON is malformed or inconsistent. */
public class GestureFormatException extends RuntimeException {
    public GestureFormatException(String message) {
        super(message);
    }

    public GestureFormatException(String message, Throwable cause) {
        super(message, cause);
    }
}
