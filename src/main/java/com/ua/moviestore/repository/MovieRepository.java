package com.ua.moviestore.repository;

import com.ua.moviestore.domain.Movie;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Optional;

public interface MovieRepository {

    List<Movie> findAll();

    List<Movie> findByGenre(String genre);

    Page<Movie> findPage(String genre, Double minRating, Pageable pageable);

    Page<Movie> findTopRated(Pageable pageable);

    Double averageReviewRating(Long movieId);

    List<Movie> search(String query);

    List<Movie> findSimilar(Long movieId, int limit);

    Optional<Movie> findById(Long id);

    Movie save(Movie movie);

    boolean deleteById(Long id);

    void deleteAll();
}
