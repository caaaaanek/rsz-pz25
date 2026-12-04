package com.ua.moviestore.repository;

import com.ua.moviestore.domain.Movie;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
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
