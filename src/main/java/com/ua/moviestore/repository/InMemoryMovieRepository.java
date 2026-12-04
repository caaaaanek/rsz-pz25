package com.ua.moviestore.repository;

import com.ua.moviestore.domain.Movie;
import org.springframework.context.annotation.Profile;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

// стара реалізація в пам'яті — лише під профілем inmemory, щоб не конфліктувати з JPA
@Repository
@Profile("inmemory")
public class InMemoryMovieRepository implements MovieRepository {

    private final Map<Long, Movie> storage = new ConcurrentHashMap<>();
    private final AtomicLong sequence = new AtomicLong(0);

    @Override
    public List<Movie> findAll() {
        return new ArrayList<>(storage.values());
    }

    @Override
    public List<Movie> findByGenre(String genre) {
        return storage.values().stream()
                .filter(m -> genre.equalsIgnoreCase(m.getGenre()))
                .toList();
    }

    @Override
    public Page<Movie> findPage(String genre, Double minRating, Pageable pageable) {
        // спрощено: сортування лише за id (Sort з Pageable тут не враховується)
        List<Movie> all = storage.values().stream()
                .filter(m -> genre == null || genre.equalsIgnoreCase(m.getGenre()))
                .filter(m -> minRating == null || (m.getRating() != null && m.getRating() >= minRating))
                .sorted(Comparator.comparing(Movie::getId))
                .toList();
        int from = (int) Math.min(pageable.getOffset(), all.size());
        int to = Math.min(from + pageable.getPageSize(), all.size());
        return new PageImpl<>(all.subList(from, to), pageable, all.size());
    }

    @Override
    public Page<Movie> findTopRated(Pageable pageable) {
        return findPage(null, 8.0, pageable);
    }

    @Override
    public Double averageReviewRating(Long movieId) {
        throw new UnsupportedOperationException("збережена функція є лише в PostgreSQL");
    }

    @Override
    public List<Movie> search(String query) {
        throw new UnsupportedOperationException("повнотекстовий пошук є лише в PostgreSQL");
    }

    @Override
    public List<Movie> findSimilar(Long movieId, int limit) {
        throw new UnsupportedOperationException("pgvector є лише в PostgreSQL");
    }

    @Override
    public Optional<Movie> findById(Long id) {
        return Optional.ofNullable(storage.get(id));
    }

    @Override
    public Movie save(Movie movie) {
        if (movie.getId() == null) {
            movie.setId(sequence.incrementAndGet());
        }
        storage.put(movie.getId(), movie);
        return movie;
    }

    @Override
    public boolean deleteById(Long id) {
        return storage.remove(id) != null;
    }

    @Override
    public void deleteAll() {
        storage.clear();
    }
}
