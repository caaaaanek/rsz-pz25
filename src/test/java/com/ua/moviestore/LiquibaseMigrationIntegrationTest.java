package com.ua.moviestore;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

// схему створює Liquibase: перевіряємо службову таблицю й зовнішній ключ безпосередньо в Postgres
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class LiquibaseMigrationIntegrationTest {

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void allChangeSetsAreAppliedInOrder() {
        List<String> ids = jdbc.queryForList(
                "SELECT id FROM databasechangelog ORDER BY orderexecuted", String.class);

        assertThat(ids).containsExactly(
                "001-create-movies", "002-create-reviews", "003-seed-movies",
                "004-seed-reviews", "005-seed-more-movies",
                "006-create-top-rated-view", "006-create-avg-review-rating-function",
                "007-fts-search-vector", "008-pgvector-embedding");
    }

    @Test
    void reviewsReferenceMoviesWithCascadeDelete() {
        String deleteRule = jdbc.queryForObject("""
                SELECT rc.delete_rule
                FROM information_schema.referential_constraints rc
                WHERE rc.constraint_name = 'fk_reviews_movie'
                """, String.class);

        assertThat(deleteRule).isEqualTo("CASCADE");
    }

    @Test
    void viewAndFunctionExistInDatabase() {
        Integer views = jdbc.queryForObject(
                "SELECT count(*) FROM information_schema.views WHERE table_name = 'top_rated_movies'", Integer.class);
        Integer functions = jdbc.queryForObject(
                "SELECT count(*) FROM information_schema.routines WHERE routine_name = 'avg_review_rating'", Integer.class);

        assertThat(views).isEqualTo(1);
        assertThat(functions).isEqualTo(1);
    }

    @Test
    void searchVectorHasGinIndexAndVectorExtensionIsInstalled() {
        String indexDef = jdbc.queryForObject(
                "SELECT indexdef FROM pg_indexes WHERE indexname = 'idx_movies_search_vector'", String.class);
        Integer vectorExtension = jdbc.queryForObject(
                "SELECT count(*) FROM pg_extension WHERE extname = 'vector'", Integer.class);

        assertThat(indexDef).contains("USING gin");
        assertThat(vectorExtension).isEqualTo(1);
    }

    @Test
    void triggersFillSearchVectorAndEmbeddingOnInsert() {
        Long id = jdbc.queryForObject("""
                INSERT INTO movies (title, director, price, genre, rating, release_year, duration_minutes)
                VALUES ('Тригерний фільм', 'Режисер', 100, 'Драма', 8.0, 2020, 120) RETURNING id
                """, Long.class);

        Boolean filled = jdbc.queryForObject(
                "SELECT search_vector IS NOT NULL AND embedding IS NOT NULL FROM movies WHERE id = ?",
                Boolean.class, id);
        Boolean matches = jdbc.queryForObject(
                "SELECT search_vector @@ plainto_tsquery('simple', 'тригерний') FROM movies WHERE id = ?",
                Boolean.class, id);

        assertThat(filled).isTrue();
        assertThat(matches).isTrue();
        jdbc.update("DELETE FROM movies WHERE id = ?", id);
    }

    @Test
    void identityCounterIsShiftedPastSeededIds() {
        // після сиду з явними id лічильник має видавати наступний вільний id (а не 1)
        Long next = jdbc.queryForObject(
                "SELECT nextval(pg_get_serial_sequence('movies', 'id'))", Long.class);

        assertThat(next).isGreaterThanOrEqualTo(24L);
    }
}
