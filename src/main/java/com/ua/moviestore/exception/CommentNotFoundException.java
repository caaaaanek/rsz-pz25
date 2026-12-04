package com.ua.moviestore.exception;

// 404 формує GlobalExceptionHandler зі структурованим тілом ErrorResponse
public class CommentNotFoundException extends RuntimeException {
    public CommentNotFoundException(String id) {
        super("Коментар з id=" + id + " не знайдено");
    }
}
