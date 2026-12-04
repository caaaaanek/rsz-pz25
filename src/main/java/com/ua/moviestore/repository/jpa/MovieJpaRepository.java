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

    // нативний SQL до VIEW; для Page потрібен окремий countQuery, ORDER BY додає Pageable
    @Query(value = "SELECT * FROM top_rated_movies",
            countQuery = "SELECT count(*) FROM top_rated_movies",
            nativeQuery = true)
    Page<Movie> findTopRated(Pageable pageable);

    // виклик збереженої функції — звичайний нативний SELECT
    @Query(value = "SELECT avg_review_rating(:movieId)", nativeQuery = true)
    Double averageReviewRating(@Param("movieId") Long movieId);

    // FTS: @@ — «вектор відповідає запиту», ts_rank — релевантність; GIN-індекс по search_vector
    @Query(value = """
            SELECT * FROM movies
            WHERE search_vector @@ plainto_tsquery('simple', :q)
            ORDER BY ts_rank(search_vector, plainto_tsquery('simple', :q)) DESC, id
            LIMIT 50
            """, nativeQuery = true)
    List<Movie> searchFullText(@Param("q") String q);

    // pgvector: <-> — евклідова відстань між векторами; найближчі = найсхожіші
    @Query(value = """
            SELECT m.* FROM movies m
            JOIN movies target ON target.id = :id
            WHERE m.id <> target.id AND m.embedding IS NOT NULL
            ORDER BY m.embedding <-> target.embedding, m.id
            LIMIT :limit
            """, nativeQuery = true)
    List<Movie> findSimilar(@Param("id") Long id, @Param("limit") int limit);
}
