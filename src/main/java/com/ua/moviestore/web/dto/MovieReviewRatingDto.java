package com.ua.moviestore.web.dto;

// результат збереженої функції avg_review_rating; averageReviewRating = null, якщо рецензій немає
public record MovieReviewRatingDto(Long movieId, Double averageReviewRating) {
}
