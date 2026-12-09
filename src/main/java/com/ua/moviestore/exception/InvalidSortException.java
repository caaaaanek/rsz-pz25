package com.ua.moviestore.exception;

public class InvalidSortException extends RuntimeException {
    public InvalidSortException(String property) {
        super("Неможливо сортувати за полем '" + property + "'");
    }
}
