package com.ua.moviestore.repository.jpa;

import com.ua.moviestore.domain.Review;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ReviewJpaRepository extends JpaRepository<Review, Long> {

    @Override
    @EntityGraph(attributePaths = "movie")
    List<Review> findAll(Sort sort);

    @Override
    @EntityGraph(attributePaths = "movie")
    Page<Review> findAll(Pageable pageable);

    @EntityGraph(attributePaths = "movie")
    List<Review> findByMovieIdOrderById(Long movieId);

    @EntityGraph(attributePaths = "movie")
    Page<Review> findByMovieId(Long movieId, Pageable pageable);
}
