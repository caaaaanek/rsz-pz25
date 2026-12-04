package com.ua.moviestore.repository.jpa;

import com.ua.moviestore.domain.Review;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ReviewJpaRepository extends JpaRepository<Review, Long> {

    List<Review> findByMovieIdOrderById(Long movieId);

    // похідний метод (derived query): Spring Data будує запит з імені — WHERE movie_id = ? + LIMIT/OFFSET + count
    Page<Review> findByMovieId(Long movieId, Pageable pageable);
}
