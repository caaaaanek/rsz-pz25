package com.ua.moviestore.web.dto;

public record ReviewCardDto(Long id, Long movieId, String movieTitle, String author,
                            Integer rating, String title) {
}
