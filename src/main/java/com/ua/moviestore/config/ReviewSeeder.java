package com.ua.moviestore.config;

import com.ua.moviestore.domain.Movie;
import com.ua.moviestore.domain.Review;
import com.ua.moviestore.repository.MovieRepository;
import com.ua.moviestore.repository.ReviewRepository;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.stream.Collectors;

@Component
@Order(2)   // після MovieSeeder — рецензії посилаються на фільми
public class ReviewSeeder implements ApplicationRunner {

    private final ReviewRepository repository;

    private final MovieRepository movieRepository;

    public ReviewSeeder(ReviewRepository repository, MovieRepository movieRepository) {
        this.repository = repository;
        this.movieRepository = movieRepository;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!repository.findAll().isEmpty()) {
            return;
        }
        // id фільмів у БД призначає Postgres, тож шукаємо фільм за назвою
        Map<String, Long> movieIds = movieRepository.findAll().stream()
                .collect(Collectors.toMap(Movie::getTitle, Movie::getId, (a, b) -> a));

        seed(movieIds, "Тіні забутих предків", "Олена К.", 10, "Поезія на екрані",
                "Кожен кадр — як картина, а музика тримає до останньої хвилини.",
                LocalDateTime.of(2026, 10, 2, 18, 30));
        seed(movieIds, "Тіні забутих предків", "Андрій М.", 8, "Класика, яку варто знати",
                "Не найлегший для перегляду фільм, але дуже атмосферний.",
                LocalDateTime.of(2026, 10, 5, 21, 10));
        seed(movieIds, "Інтерстеллар", "Ірина Т.", 9, "Космос і почуття",
                "Наукова частина вражає, а сцена з повідомленнями — найсильніша.",
                LocalDateTime.of(2026, 10, 12, 20, 0));
        seed(movieIds, "Мої думки тихі", "Максим Д.", 9, "Смішно й тепло",
                "Чудова комедія про стосунки матері й сина, багато впізнаваних моментів.",
                LocalDateTime.of(2026, 11, 1, 19, 45));
        seed(movieIds, "Памфір", "Софія Л.", 8, "Напружено до кінця",
                "Сильна головна роль і неймовірна атмосфера Маланки.",
                LocalDateTime.of(2026, 11, 20, 22, 15));
    }

    private void seed(Map<String, Long> movieIds, String movieTitle, String author, int rating,
                      String title, String text, LocalDateTime createdAt) {
        Long movieId = movieIds.get(movieTitle);
        if (movieId != null) {
            repository.save(new Review(null, movieId, author, rating, title, text, createdAt));
        }
    }
}
