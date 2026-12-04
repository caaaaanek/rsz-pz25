package com.ua.moviestore.repository.jpa;

import com.ua.moviestore.domain.Movie;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface MovieJpaRepository extends JpaRepository<Movie, Long> {

    List<Movie> findByGenreIgnoreCaseOrderById(String genre);

    // кожен фільтр необов'язковий (null — умова не застосовується); сторінку й ORDER BY задає Pageable
    @Query("""
            SELECT m FROM Movie m
            WHERE (:genre IS NULL OR LOWER(m.genre) = LOWER(CAST(:genre AS string)))
              AND (:minRating IS NULL OR m.rating >= :minRating)
            """)
    Page<Movie> findPage(@Param("genre") String genre,
                         @Param("minRating") Double minRating,
                         Pageable pageable);
}
