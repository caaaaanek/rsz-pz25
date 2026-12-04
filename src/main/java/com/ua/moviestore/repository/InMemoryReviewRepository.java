package com.ua.moviestore.repository;

import com.ua.moviestore.domain.Review;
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
public class InMemoryReviewRepository implements ReviewRepository {

    private final Map<Long, Review> storage = new ConcurrentHashMap<>();
    private final AtomicLong sequence = new AtomicLong(0);

    @Override
    public List<Review> findAll() {
        return new ArrayList<>(storage.values());
    }

    @Override
    public List<Review> findByMovieId(Long movieId) {
        return storage.values().stream()
                .filter(r -> movieId.equals(r.getMovieId()))
                .toList();
    }

    @Override
    public Optional<Review> findById(Long id) {
        return Optional.ofNullable(storage.get(id));
    }

    @Override
    public Review save(Review review) {
        if (review.getId() == null) {
            review.setId(sequence.incrementAndGet());
        }
        storage.put(review.getId(), review);
        return review;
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
