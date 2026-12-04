package com.ua.moviestore.web.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

// вхідний DTO коментаря — без id, movieId (зі шляху) і createdAt (їх задає сервер)
public record CommentRequest(
        @NotBlank(message = "автор обов'язковий") String author,
        @NotNull(message = "оцінка обов'язкова")
        @Min(value = 1, message = "оцінка має бути від 1 до 5")
        @Max(value = 5, message = "оцінка має бути від 1 до 5") Integer rating,
        @NotBlank(message = "текст обов'язковий")
        @Size(max = 1000, message = "текст не довший за 1000 символів") String text) {
}
