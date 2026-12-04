package com.ua.moviestore.repository.jpa;

import com.ua.moviestore.PostgresContainerConfiguration;
import com.ua.moviestore.domain.Movie;
import com.ua.moviestore.domain.Review;
import org.hibernate.Hibernate;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

// generate_statistics — Hibernate рахує виконані SQL-запити: так перевіряємо N+1 без читання логів
@DataJpaTest(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(PostgresContainerConfiguration.class)
class ReviewJpaRepositoryDataJpaTest {

    @Autowired
    private ReviewJpaRepository reviews;

    @Autowired
    private MovieJpaRepository movies;

    @Autowired
    private TestEntityManager em;

    private Statistics statistics;

    @BeforeEach
    void startFromEmptyTables() {
        reviews.deleteAllInBatch();
        movies.deleteAllInBatch();
        statistics = em.getEntityManager().getEntityManagerFactory()
                .unwrap(SessionFactory.class).getStatistics();
    }

    private Movie givenMovie(String title) {
        return em.persist(new Movie(null, title, "Режисер", new BigDecimal("150.00"), 2020, 120,
                "/posters/x.jpg", "Опис", "Драма", 8.0));
    }

    private Review givenReview(Movie movie, String title) {
        return em.persist(new Review(null, movie.getId(), null, "Автор", 8, title, "Текст", LocalDateTime.now()));
    }

    // 5 фільмів по одній рецензії; контекст очищено, щоб фільми довелося читати з БД
    private void givenFiveMoviesWithOneReviewEach() {
        for (int i = 1; i <= 5; i++) {
            givenReview(givenMovie("Фільм " + i), "Рецензія " + i);
        }
        em.flush();
        em.clear();
        statistics.clear();
    }

    @Test
    void findByMovieId_derivedQueryReturnsPageOfThisMovie() {
        Movie first = givenMovie("Перший");
        Movie second = givenMovie("Другий");
        givenReview(first, "П1");
        givenReview(first, "П2");
        givenReview(first, "П3");
        givenReview(second, "Д1");
        em.flush();

        Page<Review> page = reviews.findByMovieId(first.getId(),
                PageRequest.of(0, 2, Sort.by(Sort.Direction.DESC, "title")));

        assertThat(page.getContent()).extracting(Review::getTitle).containsExactly("П3", "П2");
        assertThat(page.getTotalElements()).isEqualTo(3);
        assertThat(page.getTotalPages()).isEqualTo(2);
    }

    @Test
    void deletingMovie_cascadesItsReviewsInDatabase() {
        Movie movie = givenMovie("Фільм");
        Review review = givenReview(movie, "Рецензія");
        em.flush();
        em.clear();

        movies.deleteById(movie.getId());
        em.flush();
        em.clear();

        // рецензію видалила сама БД (FK ON DELETE CASCADE), а не Hibernate
        assertThat(reviews.findById(review.getId())).isEmpty();
    }

    @Test
    void nPlusOne_plainQueryLoadsEachMovieWithSeparateStatement() {
        givenFiveMoviesWithOneReviewEach();

        List<Review> list = em.getEntityManager()
                .createQuery("SELECT r FROM Review r ORDER BY r.id", Review.class)
                .getResultList();
        list.forEach(r -> r.getMovie().getTitle());   // так робить маппер, коли кладе movieTitle у картку

        // 1 запит на рецензії + по одному на фільм кожної з 5 рецензій
        assertThat(statistics.getPrepareStatementCount()).isEqualTo(1 + 5);
    }

    @Test
    void entityGraph_findAllLoadsMoviesInSameStatement() {
        givenFiveMoviesWithOneReviewEach();

        List<Review> list = reviews.findAll(Sort.by("id"));
        list.forEach(r -> r.getMovie().getTitle());

        assertThat(list).hasSize(5).allMatch(r -> Hibernate.isInitialized(r.getMovie()));
        assertThat(statistics.getPrepareStatementCount()).isEqualTo(1);
    }

    @Test
    void entityGraph_pageNeedsOnlySelectAndCount() {
        givenFiveMoviesWithOneReviewEach();

        Page<Review> page = reviews.findAll(PageRequest.of(0, 2, Sort.by("id")));
        page.forEach(r -> r.getMovie().getTitle());

        // SELECT ... LEFT JOIN movies + SELECT count(*) для Page — і жодного запиту на кожен рядок
        assertThat(statistics.getPrepareStatementCount()).isEqualTo(2);
    }
}
