package com.ua.moviestore.repository;

import com.ua.moviestore.domain.Review;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Optional;

public interface ReviewRepository {

    List<Review> findAll();

    List<Review> findByMovieId(Long movieId);

    Page<Review> findPage(Long movieId, Pageable pageable);

    Optional<Review> findById(Long id);

    Review save(Review review);

    boolean deleteById(Long id);

    void deleteAll();
}
