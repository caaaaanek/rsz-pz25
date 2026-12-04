package com.ua.moviestore.repository.jpa;

import com.ua.moviestore.domain.Review;
import com.ua.moviestore.repository.ReviewRepository;
import org.springframework.context.annotation.Primary;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

// адаптер: реалізує наш ReviewRepository поверх Spring Data — сервіс про JPA не знає
@Repository
@Primary
public class JpaReviewRepositoryAdapter implements ReviewRepository {

    private final ReviewJpaRepository jpa;

    public JpaReviewRepositoryAdapter(ReviewJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public List<Review> findAll() {
        return jpa.findAll(Sort.by("id"));
    }

    @Override
    public List<Review> findByMovieId(Long movieId) {
        return jpa.findByMovieIdOrderById(movieId);
    }

    @Override
    public Page<Review> findPage(Long movieId, Pageable pageable) {
        return movieId == null ? jpa.findAll(pageable) : jpa.findByMovieId(movieId, pageable);
    }

    @Override
    public Optional<Review> findById(Long id) {
        return jpa.findById(id);
    }

    @Override
    public Review save(Review review) {
        return jpa.save(review);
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
