package com.ua.moviestore.web.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;

public record MovieRequest(
        @NotBlank(message = "назва обов'язкова") String title,
        @NotBlank(message = "режисер обов'язковий") String director,
        @NotNull(message = "ціна обов'язкова")
        @Positive(message = "ціна має бути додатною") BigDecimal price,
        @Positive(message = "рік має бути додатним") Integer year,
        @Positive(message = "тривалість має бути додатною") Integer durationMinutes,
        String posterUrl,
        String description,
        @NotBlank(message = "жанр обов'язковий") String genre,
        @DecimalMin(value = "0.0", message = "рейтинг не може бути меншим за 0")
        @DecimalMax(value = "10.0", message = "рейтинг не може бути більшим за 10") Double rating) {
}
