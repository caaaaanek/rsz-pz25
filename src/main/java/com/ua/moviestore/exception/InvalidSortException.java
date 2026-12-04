package com.ua.moviestore.exception;

// 400 формує GlobalExceptionHandler зі структурованим тілом ErrorResponse
public class InvalidSortException extends RuntimeException {
    public InvalidSortException(String property) {
        super("Неможливо сортувати за полем '" + property + "'");
    }
}
