package com.ua.moviestore.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ua.moviestore.TestcontainersConfiguration;
import com.ua.moviestore.repository.CommentRepository;
import com.ua.moviestore.repository.MovieRepository;
import com.ua.moviestore.repository.ReviewRepository;
import com.ua.moviestore.web.dto.CommentRequest;
import com.ua.moviestore.web.dto.MovieRequest;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// фільм — у PostgreSQL, коментарі — у MongoDB; обидва сховища справжні (Testcontainers)
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class CommentApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private MovieRepository movieRepository;

    @Autowired
    private ReviewRepository reviewRepository;

    @Autowired
    private CommentRepository commentRepository;

    @BeforeEach
    void clearBothStores() {
        commentRepository.deleteAll();
        reviewRepository.deleteAll();
        movieRepository.deleteAll();
    }

    private long givenMovie(String title) throws Exception {
        MovieRequest request = new MovieRequest(title, "Режисер", new BigDecimal("150.00"),
                2020, 120, "/posters/x.jpg", "Опис", "Драма", 8.0);
        String body = mockMvc.perform(post("/api/movies")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body).get("id").asLong();
    }

    private String givenComment(long movieId, String text) throws Exception {
        String body = mockMvc.perform(post("/api/movies/" + movieId + "/comments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CommentRequest("Олена К.", 5, text))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body).get("id").asText();
    }

    @Test
    void addThenList_newestFirst() throws Exception {
        long movieId = givenMovie("Фільм");
        givenComment(movieId, "Перший");
        Thread.sleep(5);   // createdAt з точністю до мілісекунд — щоб порядок був однозначний
        givenComment(movieId, "Другий");

        mockMvc.perform(get("/api/movies/" + movieId + "/comments"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].text", contains("Другий", "Перший")))
                .andExpect(jsonPath("$[0].movieId").value(movieId));
    }

    @Test
    void createdComment_isStoredInMongoWithServerFields() throws Exception {
        long movieId = givenMovie("Фільм");
        String id = givenComment(movieId, "Текст");

        assertThat(commentRepository.findById(id)).hasValueSatisfying(c -> {
            assertThat(c.getMovieId()).isEqualTo(movieId);
            assertThat(c.getCreatedAt()).isNotNull();
        });
    }

    @Test
    void comments_areSeparatedByMovie() throws Exception {
        long first = givenMovie("Перший");
        long second = givenMovie("Другий");
        givenComment(first, "До першого");
        givenComment(second, "До другого");

        mockMvc.perform(get("/api/movies/" + first + "/comments"))
                .andExpect(jsonPath("$[*].text", contains("До першого")));
    }

    @Test
    void comment_forMissingMovie_returns404AndNothingStored() throws Exception {
        mockMvc.perform(post("/api/movies/9999/comments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CommentRequest("А", 5, "Текст"))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Фільм з id=9999 не знайдено"));

        mockMvc.perform(get("/api/movies/9999/comments"))
                .andExpect(status().isNotFound());
        assertThat(commentRepository.findByMovieId(9999L)).isEmpty();
    }

    @Test
    void comment_invalidRating_returns400() throws Exception {
        long movieId = givenMovie("Фільм");

        mockMvc.perform(post("/api/movies/" + movieId + "/comments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CommentRequest("А", 10, "Текст"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details[0]").value("rating: оцінка має бути від 1 до 5"));
    }

    @Test
    void updateComment_changesTextAndKeepsCreatedAt() throws Exception {
        long movieId = givenMovie("Фільм");
        String id = givenComment(movieId, "Було");
        String createdAt = commentRepository.findById(id).orElseThrow().getCreatedAt().toString();

        mockMvc.perform(put("/api/movies/" + movieId + "/comments/" + id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CommentRequest("Олена К.", 4, "Стало"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.text").value("Стало"))
                .andExpect(jsonPath("$.rating").value(4));

        mockMvc.perform(get("/api/movies/" + movieId + "/comments"))
                .andExpect(jsonPath("$[0].text").value("Стало"))
                .andExpect(jsonPath("$[0].createdAt").value(createdAt));
    }

    @Test
    void updateComment_viaAnotherMovie_returns404AndKeepsText() throws Exception {
        long first = givenMovie("Перший");
        long second = givenMovie("Другий");
        String id = givenComment(first, "Мій коментар");

        mockMvc.perform(put("/api/movies/" + second + "/comments/" + id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CommentRequest("Чужий", 1, "Зламав"))))
                .andExpect(status().isNotFound());
        assertThat(commentRepository.findById(id).orElseThrow().getText()).isEqualTo("Мій коментар");
    }

    @Test
    void deleteComment_thenItIsGone() throws Exception {
        long movieId = givenMovie("Фільм");
        String id = givenComment(movieId, "Видалити мене");

        mockMvc.perform(delete("/api/movies/" + movieId + "/comments/" + id))
                .andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/movies/" + movieId + "/comments/" + id))
                .andExpect(status().isNotFound());
    }

    @Test
    void deleteComment_viaAnotherMovie_returns404() throws Exception {
        long first = givenMovie("Перший");
        long second = givenMovie("Другий");
        String id = givenComment(first, "Мій коментар");

        mockMvc.perform(delete("/api/movies/" + second + "/comments/" + id))
                .andExpect(status().isNotFound());
        assertThat(commentRepository.findById(id)).isPresent();
    }

    @Test
    void deleteMovie_alsoRemovesItsCommentsFromMongo() throws Exception {
        long movieId = givenMovie("Фільм");
        givenComment(movieId, "Коментар 1");
        givenComment(movieId, "Коментар 2");

        mockMvc.perform(delete("/api/movies/" + movieId))
                .andExpect(status().isNoContent());

        assertThat(commentRepository.findByMovieId(movieId)).isEmpty();
    }
}
