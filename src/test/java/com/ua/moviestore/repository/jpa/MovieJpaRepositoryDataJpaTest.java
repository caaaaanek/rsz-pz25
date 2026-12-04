package com.ua.moviestore.repository.jpa;

import com.ua.moviestore.PostgresContainerConfiguration;
import com.ua.moviestore.domain.Movie;
import com.ua.moviestore.domain.Review;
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

// зріз JPA: лише репозиторії й сутності, без веб-шару й сервісів; БД — справжній PostgreSQL у контейнері
// (replace = NONE вимикає підміну на вбудовану БД). Кожен тест — у транзакції, що відкочується наприкінці.
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(PostgresContainerConfiguration.class)
class MovieJpaRepositoryDataJpaTest {

    @Autowired
    private MovieJpaRepository movies;

    @Autowired
    private ReviewJpaRepository reviews;

    @Autowired
    private TestEntityManager em;

    // прибираємо стартовий сід у межах транзакції тесту — після відкату він повернеться
    @BeforeEach
    void startFromEmptyTables() {
        reviews.deleteAllInBatch();
        movies.deleteAllInBatch();
    }

    private Movie givenMovie(String title, String genre, double rating) {
        return givenMovie(title, "Режисер", genre, "Опис", rating);
    }

    private Movie givenMovie(String title, String director, String genre, String description, double rating) {
        Movie movie = em.persist(new Movie(null, title, director, new BigDecimal("150.00"), 2020, 120,
                "/posters/x.jpg", description, genre, rating));
        em.flush();   // INSERT уже в БД — тригери заповнили search_vector і embedding
        return movie;
    }

    @Test
    void findPage_25Movies_size10_returns10AndTotals() {
        for (int i = 1; i <= 25; i++) {
            givenMovie("Фільм " + i, "Драма", 5.0);
        }

        Page<Movie> first = movies.findPage(null, null, PageRequest.of(0, 10));
        Page<Movie> last = movies.findPage(null, null, PageRequest.of(2, 10));

        assertThat(first.getContent()).hasSize(10);
        assertThat(first.getTotalElements()).isEqualTo(25);
        assertThat(first.getTotalPages()).isEqualTo(3);
        assertThat(last.getContent()).hasSize(5);
    }

    @Test
    void findPage_sortsBySortFromPageable() {
        givenMovie("Шість", "Драма", 6.0);
        givenMovie("Дев'ять", "Драма", 9.0);
        givenMovie("Сім", "Драма", 7.0);

        Page<Movie> page = movies.findPage(null, null, PageRequest.of(0, 2, Sort.by(Sort.Direction.DESC, "rating")));

        assertThat(page.getContent()).extracting(Movie::getTitle).containsExactly("Дев'ять", "Сім");
    }

    @Test
    void findPage_appliesOptionalFilters() {
        givenMovie("Сильна драма", "Драма", 8.5);
        givenMovie("Слабка драма", "Драма", 6.0);
        givenMovie("Комедія", "Комедія", 9.0);

        assertThat(movies.findPage("ДРАМА", 8.0, PageRequest.of(0, 10)).getContent())
                .extracting(Movie::getTitle).containsExactly("Сильна драма");
        assertThat(movies.findPage(null, 8.0, PageRequest.of(0, 10)).getTotalElements()).isEqualTo(2);
        assertThat(movies.findPage("драма", null, PageRequest.of(0, 10)).getTotalElements()).isEqualTo(2);
    }

    @Test
    void findByGenre_derivedQueryIgnoresCase() {
        givenMovie("Драма", "Драма", 7.0);
        givenMovie("Комедія", "Комедія", 7.0);

        assertThat(movies.findByGenreIgnoreCaseOrderById("дРаМа"))
                .extracting(Movie::getTitle).containsExactly("Драма");
    }

    @Test
    void searchFullText_findsByWholeWord_notSubstring() {
        givenMovie("Космічна одіссея", "Режисер", "Наукова фантастика", "Подорож до Юпітера", 8.3);

        assertThat(movies.searchFullText("космічна")).extracting(Movie::getTitle).containsExactly("Космічна одіссея");
        // FTS порівнює слова (лексеми), а не підрядки: частина слова не збігається, на відміну від LIKE '%косм%'
        assertThat(movies.searchFullText("косм")).isEmpty();
    }

    @Test
    void searchFullText_moreWordsNarrowResult() {
        givenMovie("Початок", "Крістофер Нолан", "Наукова фантастика", "Сни всередині снів", 8.8);
        givenMovie("Темний лицар", "Крістофер Нолан", "Бойовик", "Бетмен проти Джокера", 9.0);

        assertThat(movies.searchFullText("нолан")).hasSize(2);
        assertThat(movies.searchFullText("нолан фантастика"))
                .extracting(Movie::getTitle).containsExactly("Початок");
    }

    @Test
    void searchFullText_ranksTitleMatchAboveDescriptionMatch() {
        givenMovie("Інший фільм", "Режисер", "Драма", "Тут слово море лише в описі", 7.0);
        givenMovie("Море", "Режисер", "Драма", "Опис без ключового слова", 7.0);

        assertThat(movies.searchFullText("море"))
                .extracting(Movie::getTitle).containsExactly("Море", "Інший фільм");
    }

    @Test
    void searchFullText_ranksMoreOccurrencesHigher() {
        givenMovie("Перший", "Режисер", "Драма", "Про море", 7.0);
        givenMovie("Другий", "Режисер", "Драма", "Море, море і ще раз море", 7.0);

        assertThat(movies.searchFullText("море"))
                .extracting(Movie::getTitle).containsExactly("Другий", "Перший");
    }

    @Test
    void searchFullText_seesNewTitleAfterUpdateThanksToTrigger() {
        Movie movie = givenMovie("Стара назва", "Драма", 7.0);

        movie.setTitle("Нова назва");
        em.flush();   // UPDATE → тригер перерахував search_vector

        assertThat(movies.searchFullText("нова")).extracting(Movie::getId).containsExactly(movie.getId());
        assertThat(movies.searchFullText("стара")).isEmpty();
    }

    @Test
    void findTopRated_readsOnlyRatingAtLeast8FromView() {
        givenMovie("Шедевр", "Драма", 9.5);
        givenMovie("Межа", "Драма", 8.0);
        givenMovie("Середній", "Драма", 7.9);

        Page<Movie> top = movies.findTopRated(PageRequest.of(0, 10, Sort.by(Sort.Direction.DESC, "rating")));

        assertThat(top.getContent()).extracting(Movie::getTitle).containsExactly("Шедевр", "Межа");
        assertThat(top.getTotalElements()).isEqualTo(2);
    }

    @Test
    void averageReviewRating_callsStoredFunction() {
        Movie movie = givenMovie("З оцінками", "Драма", 8.0);
        for (int rating : List.of(10, 7, 8)) {
            em.persist(new Review(null, movie.getId(), null, "Автор", rating, "Т", "Текст", LocalDateTime.now()));
        }
        em.flush();

        assertThat(movies.averageReviewRating(movie.getId())).isEqualTo(8.33);
        assertThat(movies.averageReviewRating(givenMovie("Без оцінок", "Драма", 8.0).getId())).isNull();
    }

    @Test
    void findSimilar_returnsSameGenreNearestFirst() {
        Movie target = givenMovie("Ціль", "Наукова фантастика", 8.7);
        givenMovie("Близька НФ", "Наукова фантастика", 8.5);
        givenMovie("Комедія з тим самим рейтингом", "Комедія", 8.7);
        givenMovie("Далека НФ", "Наукова фантастика", 3.0);

        assertThat(movies.findSimilar(target.getId(), 2))
                .extracting(Movie::getTitle).containsExactly("Близька НФ", "Далека НФ");
    }
}
