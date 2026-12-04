package com.ua.moviestore.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ua.moviestore.exception.MovieNotFoundException;
import com.ua.moviestore.exception.ReviewNotFoundException;
import com.ua.moviestore.service.ReviewService;
import com.ua.moviestore.web.dto.PageDto;
import com.ua.moviestore.web.dto.ReviewCardDto;
import com.ua.moviestore.web.dto.ReviewDetailDto;
import com.ua.moviestore.web.dto.ReviewRequest;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItems;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ReviewController.class)
class ReviewControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private ReviewService reviewService;

    private ReviewDetailDto detail() {
        return new ReviewDetailDto(1L, 1L, "Олена К.", 10, "Поезія на екрані", "Текст",
                LocalDateTime.of(2026, 10, 2, 18, 30));
    }

    private ReviewRequest validRequest(Long movieId) {
        return new ReviewRequest(movieId, "Олена К.", 10, "Поезія на екрані", "Текст");
    }

    private String json(Object body) throws Exception {
        return objectMapper.writeValueAsString(body);
    }

    @Test
    void page_bindsMovieIdAndPageable() throws Exception {
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        when(reviewService.findPage(eq(1L), pageable.capture())).thenReturn(new PageDto<>(
                List.of(new ReviewCardDto(1L, 1L, "Тіні забутих предків", "Олена К.", 10, "Поезія на екрані")), 0, 1, 2, 2));

        mockMvc.perform(get("/api/reviews/page")
                        .param("movieId", "1").param("size", "1").param("sort", "rating,desc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].author").value("Олена К."))
                .andExpect(jsonPath("$.totalPages").value(2));

        assertThat(pageable.getValue().getPageSize()).isEqualTo(1);
        assertThat(pageable.getValue().getSort()).isEqualTo(Sort.by(Sort.Direction.DESC, "rating"));
    }

    @Test
    void list_returnsCards() throws Exception {
        when(reviewService.findAll(null)).thenReturn(List.of(
                new ReviewCardDto(1L, 1L, "Тіні забутих предків", "Олена К.", 10, "Поезія на екрані")));

        mockMvc.perform(get("/api/reviews"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(1))
                .andExpect(jsonPath("$[0].author").value("Олена К."))
                .andExpect(jsonPath("$[0].text").doesNotExist());
    }

    @Test
    void list_passesMovieIdToService() throws Exception {
        when(reviewService.findAll(1L)).thenReturn(List.of());

        mockMvc.perform(get("/api/reviews").param("movieId", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
        verify(reviewService).findAll(1L);
    }

    @Test
    void getOne_returnsDetailWithCreatedAt() throws Exception {
        when(reviewService.findById(1L)).thenReturn(detail());

        mockMvc.perform(get("/api/reviews/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.text").value("Текст"))
                .andExpect(jsonPath("$.createdAt").value("2026-10-02T18:30:00"));
    }

    @Test
    void getOne_missing_returns404WithErrorBody() throws Exception {
        when(reviewService.findById(999L)).thenThrow(new ReviewNotFoundException(999L));

        mockMvc.perform(get("/api/reviews/999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("Not Found"))
                .andExpect(jsonPath("$.message").value("Рецензію з id=999 не знайдено"));
    }

    @Test
    void create_returns201() throws Exception {
        when(reviewService.create(any(ReviewRequest.class))).thenReturn(detail());

        mockMvc.perform(post("/api/reviews")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(validRequest(1L))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(1));
    }

    @Test
    void create_forMissingMovie_returns404() throws Exception {
        when(reviewService.create(any(ReviewRequest.class))).thenThrow(new MovieNotFoundException(999L));

        mockMvc.perform(post("/api/reviews")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(validRequest(999L))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Фільм з id=999 не знайдено"));
    }

    @Test
    void create_invalid_returns400WithDetails() throws Exception {
        // без movieId, оцінка 0, без заголовка і тексту
        String invalid = """
                { "author": "Олена К.", "rating": 0 }
                """;

        mockMvc.perform(post("/api/reviews")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalid))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.details.length()").value(4))
                .andExpect(jsonPath("$.details", hasItems(
                        "movieId: фільм обов'язковий",
                        "rating: оцінка має бути від 1 до 10")));
        verifyNoInteractions(reviewService);
    }

    @Test
    void update_returns200() throws Exception {
        when(reviewService.update(eq(1L), any(ReviewRequest.class))).thenReturn(detail());

        mockMvc.perform(put("/api/reviews/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(validRequest(1L))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1));
    }

    @Test
    void update_missing_returns404() throws Exception {
        when(reviewService.update(eq(999L), any(ReviewRequest.class)))
                .thenThrow(new ReviewNotFoundException(999L));

        mockMvc.perform(put("/api/reviews/999")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(validRequest(1L))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void delete_returns204() throws Exception {
        mockMvc.perform(delete("/api/reviews/1"))
                .andExpect(status().isNoContent());
        verify(reviewService).delete(1L);
    }

    @Test
    void delete_missing_returns404() throws Exception {
        doThrow(new ReviewNotFoundException(999L)).when(reviewService).delete(999L);

        mockMvc.perform(delete("/api/reviews/999"))
                .andExpect(status().isNotFound());
    }
}
