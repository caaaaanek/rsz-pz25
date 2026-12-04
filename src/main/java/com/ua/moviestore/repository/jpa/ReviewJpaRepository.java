package com.ua.moviestore.repository.jpa;

import com.ua.moviestore.domain.Review;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

// @EntityGraph(attributePaths = "movie") — підвантажити фільм ОДНИМ запитом із рецензіями (LEFT JOIN),
// інакше маппер, читаючи movie.title кожної рецензії, робить ще по запиту на фільм (N+1)
public interface ReviewJpaRepository extends JpaRepository<Review, Long> {

    @Override
    @EntityGraph(attributePaths = "movie")
    List<Review> findAll(Sort sort);

    @Override
    @EntityGraph(attributePaths = "movie")
    Page<Review> findAll(Pageable pageable);

    @EntityGraph(attributePaths = "movie")
    List<Review> findByMovieIdOrderById(Long movieId);

    // похідний метод (derived query): Spring Data будує запит з імені — WHERE movie_id = ? + LIMIT/OFFSET + count
    @EntityGraph(attributePaths = "movie")
    Page<Review> findByMovieId(Long movieId, Pageable pageable);
}
