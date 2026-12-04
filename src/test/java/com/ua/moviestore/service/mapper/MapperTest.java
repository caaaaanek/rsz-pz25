package com.ua.moviestore.service.mapper;

import com.ua.moviestore.domain.Comment;
import com.ua.moviestore.domain.Movie;
import com.ua.moviestore.domain.Review;
import com.ua.moviestore.web.dto.CommentRequest;
import com.ua.moviestore.web.dto.MovieCardDto;
import com.ua.moviestore.web.dto.MovieRequest;
import com.ua.moviestore.web.dto.ReviewRequest;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class MapperTest {

    private final MovieMapper movieMapper = new MovieMapper();
    private final ReviewMapper reviewMapper = new ReviewMapper();
    private final CommentMapper commentMapper = new CommentMapper();

    @Test
    void commentToDomain_takesMovieIdFromPathWithoutIdAndCreatedAt() {
        Comment comment = commentMapper.toDomain(7L, new CommentRequest("Олена К.", 5, "Неймовірно!"));

        assertThat(comment.getId()).isNull();
        assertThat(comment.getCreatedAt()).isNull();
        assertThat(comment.getMovieId()).isEqualTo(7L);
        assertThat(comment.getRating()).isEqualTo(5);
    }

    @Test
    void movieToDomain_copiesFieldsWithoutId() {
        MovieRequest request = new MovieRequest("Матриця", "Вачовські", new BigDecimal("179.00"),
                1999, 136, "/posters/matrix.jpg", "Опис", "Бойовик", 8.7);

        Movie movie = movieMapper.toDomain(request);

        assertThat(movie.getId()).isNull();
        assertThat(movie.getTitle()).isEqualTo("Матриця");
        assertThat(movie.getGenre()).isEqualTo("Бойовик");
        assertThat(movie.getRating()).isEqualTo(8.7);
    }

    @Test
    void movieToCard_containsOnlyCardFields() {
        Movie movie = new Movie(1L, "Матриця", "Вачовські", new BigDecimal("179.00"), 1999, 136,
                "/posters/matrix.jpg", "Опис", "Бойовик", 8.7);

        MovieCardDto card = movieMapper.toCard(movie);

        assertThat(card).isEqualTo(new MovieCardDto(1L, "Матриця", "Вачовські",
                new BigDecimal("179.00"), "/posters/matrix.jpg", 8.7));
    }

    @Test
    void reviewToDomain_copiesFieldsWithoutIdAndCreatedAt() {
        ReviewRequest request = new ReviewRequest(1L, "Олена К.", 10, "Поезія", "Текст");

        Review review = reviewMapper.toDomain(request);

        assertThat(review.getId()).isNull();
        assertThat(review.getCreatedAt()).isNull();
        assertThat(review.getMovieId()).isEqualTo(1L);
        assertThat(review.getRating()).isEqualTo(10);
    }
}
