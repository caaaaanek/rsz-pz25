package com.ua.moviestore.web.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record ReviewRequest(
        @NotNull(message = "фільм обов'язковий") Long movieId,
        @NotBlank(message = "автор обов'язковий") String author,
        @NotNull(message = "оцінка обов'язкова")
        @Min(value = 1, message = "оцінка має бути від 1 до 10")
        @Max(value = 10, message = "оцінка має бути від 1 до 10") Integer rating,
        @NotBlank(message = "заголовок обов'язковий") String title,
        @NotBlank(message = "текст обов'язковий") String text) {
}
