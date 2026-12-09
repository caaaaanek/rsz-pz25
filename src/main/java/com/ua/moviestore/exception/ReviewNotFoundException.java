package com.ua.moviestore.exception;

public class ReviewNotFoundException extends RuntimeException {
    public ReviewNotFoundException(Long id) {
        super("Рецензію з id=" + id + " не знайдено");
    }
}
