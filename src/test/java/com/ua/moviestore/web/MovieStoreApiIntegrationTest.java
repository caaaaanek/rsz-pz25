package com.ua.moviestore.web;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ua.moviestore.TestcontainersConfiguration;
import com.ua.moviestore.repository.MovieRepository;
import com.ua.moviestore.repository.ReviewRepository;
import com.ua.moviestore.web.dto.MovieRequest;
import com.ua.moviestore.web.dto.ReviewRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class MovieStoreApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private MovieRepository movieRepository;

    @Autowired
    private ReviewRepository reviewRepository;

    @BeforeEach
    void clearState() {
        reviewRepository.deleteAll();
        movieRepository.deleteAll();
    }

    private JsonNode postJson(String url, Object body) throws Exception {
        String response = mockMvc.perform(post(url)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response);
    }

    private long givenMovie(String title, String genre, double rating) throws Exception {
        MovieRequest request = new MovieRequest(title, "Режисер", new BigDecimal("150.00"),
                2020, 120, "/posters/x.jpg", "Опис", genre, rating);
        return postJson("/api/movies", request).get("id").asLong();
    }

    private JsonNode givenReview(long movieId, String title) throws Exception {
        return postJson("/api/reviews", new ReviewRequest(movieId, "Олена К.", 9, title, "Текст"));
    }

    @Test
    void getMovies_whenEmpty_returnsEmptyList() throws Exception {
        mockMvc.perform(get("/api/movies"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void getMovies_returnsExactlyWhatTestCreated() throws Exception {
        givenMovie("Фільм A", "Драма", 7.0);
        givenMovie("Фільм B", "Комедія", 8.0);

        mockMvc.perform(get("/api/movies"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].title", containsInAnyOrder("Фільм A", "Фільм B")));
    }

    @Test
    void getMovies_filtersByGenreAndMinRating() throws Exception {
        givenMovie("Сильна драма", "Драма", 8.5);
        givenMovie("Слабка драма", "Драма", 6.0);
        givenMovie("Комедія", "Комедія", 9.0);

        mockMvc.perform(get("/api/movies").param("genre", "драма").param("minRating", "8"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].title").value("Сильна драма"));
    }

    @Test
    void movie_fullCycle_createReadUpdateDelete() throws Exception {
        long id = givenMovie("Чернетка", "Драма", 7.0);

        mockMvc.perform(get("/api/movies/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Чернетка"));

        MovieRequest update = new MovieRequest("Фінальна версія", "Режисер", new BigDecimal("199.00"),
                2021, 130, "/posters/x.jpg", "Новий опис", "Драма", 8.0);
        mockMvc.perform(put("/api/movies/" + id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(update)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.title").value("Фінальна версія"));

        mockMvc.perform(delete("/api/movies/" + id))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/movies/" + id))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("Not Found"));
    }

    @Test
    void page_returnsRequestedPageSortedWithMetadata() throws Exception {
        givenMovie("Рейтинг 6", "Драма", 6.0);
        givenMovie("Рейтинг 9", "Драма", 9.0);
        givenMovie("Рейтинг 7", "Комедія", 7.0);
        givenMovie("Рейтинг 8", "Драма", 8.0);
        givenMovie("Рейтинг 5", "Комедія", 5.0);

        mockMvc.perform(get("/api/movies/page")
                        .param("page", "0").param("size", "2").param("sort", "rating,desc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].title", contains("Рейтинг 9", "Рейтинг 8")))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.totalElements").value(5))
                .andExpect(jsonPath("$.totalPages").value(3));

        mockMvc.perform(get("/api/movies/page")
                        .param("page", "2").param("size", "2").param("sort", "rating,desc"))
                .andExpect(jsonPath("$.content[*].title", contains("Рейтинг 5")));
    }

    @Test
    void page_appliesFiltersBeforePaging() throws Exception {
        givenMovie("Драма 9", "Драма", 9.0);
        givenMovie("Драма 6", "Драма", 6.0);
        givenMovie("Драма 8", "Драма", 8.0);
        givenMovie("Комедія 9", "Комедія", 9.0);

        mockMvc.perform(get("/api/movies/page")
                        .param("genre", "драма").param("minRating", "8").param("sort", "rating,asc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[*].title", contains("Драма 8", "Драма 9")));
    }

    @Test
    void page_unknownSortProperty_returns400() throws Exception {
        mockMvc.perform(get("/api/movies/page").param("sort", "foo,asc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Неможливо сортувати за полем 'foo'"));
    }

    @Test
    void deleteMovie_alsoDeletesItsReviews() throws Exception {
        long movieId = givenMovie("З рецензіями", "Драма", 8.0);
        long reviewId = givenReview(movieId, "Рецензія").get("id").asLong();

        mockMvc.perform(delete("/api/movies/" + movieId))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/reviews/" + reviewId))
                .andExpect(status().isNotFound());
    }

    @Test
    void deleteMovie_missing_returns404() throws Exception {
        mockMvc.perform(delete("/api/movies/9999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Фільм з id=9999 не знайдено"));
    }

    @Test
    void createMovie_isStoredInDatabase() throws Exception {
        long id = givenMovie("Збережений", "Драма", 7.5);

        assertThat(movieRepository.findById(id))
                .hasValueSatisfying(m -> {
                    assertThat(m.getTitle()).isEqualTo("Збережений");
                    assertThat(m.getYear()).isEqualTo(2020);
                    assertThat(m.getPrice()).isEqualByComparingTo("150.00");
                });
    }

    @Test
    void createMovie_invalid_returns400ThroughRealValidation() throws Exception {
        mockMvc.perform(post("/api/movies")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"title\": \"\", \"price\": -5 }"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.details").isArray());

        mockMvc.perform(get("/api/movies"))
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void review_fullCycle_keepsCreatedAtOnUpdate() throws Exception {
        long movieId = givenMovie("Матриця", "Бойовик", 8.7);
        JsonNode created = givenReview(movieId, "Перше враження");
        long id = created.get("id").asLong();
        String createdAt = created.get("createdAt").asText();
        assertThat(createdAt).isNotBlank();

        mockMvc.perform(put("/api/reviews/" + id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new ReviewRequest(movieId, "Олена К.", 10, "Після перегляду", "Ще краще"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Після перегляду"))
                .andExpect(jsonPath("$.createdAt").value(createdAt));

        mockMvc.perform(delete("/api/reviews/" + id))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/reviews/" + id))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Рецензію з id=" + id + " не знайдено"));
    }

    @Test
    void getReviews_filtersByMovie() throws Exception {
        long matrix = givenMovie("Матриця", "Бойовик", 8.7);
        long pamfir = givenMovie("Памфір", "Трилер", 7.4);
        givenReview(matrix, "Про Матрицю 1");
        givenReview(matrix, "Про Матрицю 2");
        givenReview(pamfir, "Про Памфір");

        mockMvc.perform(get("/api/reviews").param("movieId", String.valueOf(matrix)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].title", containsInAnyOrder("Про Матрицю 1", "Про Матрицю 2")));
    }

    @Test
    void createReview_forMissingMovie_returns404() throws Exception {
        mockMvc.perform(post("/api/reviews")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new ReviewRequest(9999L, "Олена К.", 9, "X", "Текст"))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Фільм з id=9999 не знайдено"));

        mockMvc.perform(get("/api/reviews"))
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void createReview_invalid_returns400() throws Exception {
        mockMvc.perform(post("/api/reviews")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"author\": \"Олена К.\", \"rating\": 11 }"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details.length()").value(4));
    }
}
