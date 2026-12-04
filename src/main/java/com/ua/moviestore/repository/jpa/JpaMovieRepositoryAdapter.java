package com.ua.moviestore.repository.jpa;

import com.ua.moviestore.domain.Movie;
import com.ua.moviestore.repository.MovieRepository;
import org.springframework.context.annotation.Primary;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

// адаптер: реалізує наш MovieRepository поверх Spring Data — сервіс про JPA не знає
@Repository
@Primary
public class JpaMovieRepositoryAdapter implements MovieRepository {

    private final MovieJpaRepository jpa;

    public JpaMovieRepositoryAdapter(MovieJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public List<Movie> findAll() {
        return jpa.findAll(Sort.by("id"));
    }

    @Override
    public List<Movie> findByGenre(String genre) {
        return jpa.findByGenreIgnoreCaseOrderById(genre);
    }

    @Override
    public Page<Movie> findPage(String genre, Double minRating, Pageable pageable) {
        return jpa.findPage(genre, minRating, pageable);
    }

    @Override
    public Page<Movie> findTopRated(Pageable pageable) {
        return jpa.findTopRated(pageable);
    }

    @Override
    public Double averageReviewRating(Long movieId) {
        return jpa.averageReviewRating(movieId);
    }

    @Override
    public List<Movie> search(String query) {
        return jpa.searchFullText(query);
    }

    @Override
    public List<Movie> findSimilar(Long movieId, int limit) {
        return jpa.findSimilar(movieId, limit);
    }

    @Override
    public Optional<Movie> findById(Long id) {
        return jpa.findById(id);
    }

    @Override
    public Movie save(Movie movie) {
        return jpa.save(movie);
    }

    @Override
    public boolean deleteById(Long id) {
        if (!jpa.existsById(id)) {
            return false;
        }
        jpa.deleteById(id);
        return true;
    }

    @Override
    public void deleteAll() {
        jpa.deleteAll();
    }
}
