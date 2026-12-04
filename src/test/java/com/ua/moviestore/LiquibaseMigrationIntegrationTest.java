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
                "004-seed-reviews", "005-seed-more-movies");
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
    void identityCounterIsShiftedPastSeededIds() {
        // після сиду з явними id лічильник має видавати наступний вільний id (а не 1)
        Long next = jdbc.queryForObject(
                "SELECT nextval(pg_get_serial_sequence('movies', 'id'))", Long.class);

        assertThat(next).isGreaterThanOrEqualTo(24L);
    }
}
