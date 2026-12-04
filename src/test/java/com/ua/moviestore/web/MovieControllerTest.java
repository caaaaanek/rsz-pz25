package com.ua.moviestore.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ua.moviestore.exception.InvalidSortException;
import com.ua.moviestore.exception.MovieNotFoundException;
import com.ua.moviestore.service.MovieService;
import com.ua.moviestore.web.dto.MovieCardDto;
import com.ua.moviestore.web.dto.MovieDetailDto;
import com.ua.moviestore.web.dto.MovieRequest;
import com.ua.moviestore.web.dto.MovieReviewRatingDto;
import com.ua.moviestore.web.dto.PageDto;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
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

@WebMvcTest(MovieController.class)
class MovieControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private MovieService movieService;

    private MovieDetailDto detail() {
        return new MovieDetailDto(1L, "Матриця", "Вачовські", new BigDecimal("179.00"), 1999, 136,
                "/posters/matrix.jpg", "Опис", "Бойовик", 8.7);
    }

    private MovieRequest validRequest() {
        return new MovieRequest("Матриця", "Вачовські", new BigDecimal("179.00"), 1999, 136,
                "/posters/matrix.jpg", "Опис", "Бойовик", 8.7);
    }

    private String json(Object body) throws Exception {
        return objectMapper.writeValueAsString(body);
    }

    @Test
    void top_withoutSort_defaultsToRatingDesc() throws Exception {
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        when(movieService.findTopRated(pageable.capture())).thenReturn(new PageDto<>(
                List.of(new MovieCardDto(9L, "Втеча з Шоушенка", "Френк Дарабонт",
                        new BigDecimal("159.00"), "/posters/shawshank.jpg", 9.3)),
                0, 20, 1, 1));

        mockMvc.perform(get("/api/movies/top"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].rating").value(9.3))
                .andExpect(jsonPath("$.totalElements").value(1));

        assertThat(pageable.getValue().getSort()).isEqualTo(Sort.by(Sort.Direction.DESC, "rating"));
    }

    @Test
    void top_explicitSort_overridesDefault() throws Exception {
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        when(movieService.findTopRated(pageable.capture())).thenReturn(new PageDto<>(List.of(), 1, 5, 0, 0));

        mockMvc.perform(get("/api/movies/top").param("page", "1").param("size", "5").param("sort", "price,asc"))
                .andExpect(status().isOk());

        assertThat(pageable.getValue().getPageNumber()).isEqualTo(1);
        assertThat(pageable.getValue().getSort()).isEqualTo(Sort.by(Sort.Direction.ASC, "price"));
    }

    @Test
    void averageReviewRating_returnsDto() throws Exception {
        when(movieService.averageReviewRating(1L)).thenReturn(new MovieReviewRatingDto(1L, 9.0));

        mockMvc.perform(get("/api/movies/1/average-review-rating"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.movieId").value(1))
                .andExpect(jsonPath("$.averageReviewRating").value(9.0));
    }

    @Test
    void averageReviewRating_missingMovie_returns404() throws Exception {
        when(movieService.averageReviewRating(999L)).thenThrow(new MovieNotFoundException(999L));

        mockMvc.perform(get("/api/movies/999/average-review-rating"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void search_passesQueryToService() throws Exception {
        when(movieService.search("нолан")).thenReturn(List.of(
                new MovieCardDto(6L, "Початок", "Крістофер Нолан", new BigDecimal("189.00"), "/posters/inception.jpg", 8.8)));

        mockMvc.perform(get("/api/movies/search").param("q", "нолан"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].title").value("Початок"));
    }

    @Test
    void search_withoutQ_returns400() throws Exception {
        mockMvc.perform(get("/api/movies/search"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Відсутній обов'язковий параметр 'q'"));
        verifyNoInteractions(movieService);
    }

    @Test
    void similar_defaultLimitIs5() throws Exception {
        when(movieService.findSimilar(2L, 5)).thenReturn(List.of());

        mockMvc.perform(get("/api/movies/2/similar"))
                .andExpect(status().isOk());
        verify(movieService).findSimilar(2L, 5);
    }

    @Test
    void list_returnsCards() throws Exception {
        when(movieService.findAll(null, null)).thenReturn(List.of(
                new MovieCardDto(1L, "Матриця", "Вачовські", new BigDecimal("179.00"),
                        "/posters/matrix.jpg", 8.7)));

        mockMvc.perform(get("/api/movies"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(1))
                .andExpect(jsonPath("$[0].title").value("Матриця"))
                .andExpect(jsonPath("$[0].rating").value(8.7));
    }

    @Test
    void list_passesGenreAndMinRatingToService() throws Exception {
        when(movieService.findAll("Бойовик", 8.0)).thenReturn(List.of());

        mockMvc.perform(get("/api/movies").param("genre", "Бойовик").param("minRating", "8"))
                .andExpect(status().isOk());
        verify(movieService).findAll("Бойовик", 8.0);
    }

    @Test
    void page_bindsPageableFromQueryParams() throws Exception {
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        when(movieService.findPage(eq("Драма"), eq(8.0), pageable.capture())).thenReturn(new PageDto<>(
                List.of(new MovieCardDto(9L, "Втеча з Шоушенка", "Френк Дарабонт",
                        new BigDecimal("159.00"), "/posters/shawshank.jpg", 9.3)),
                1, 2, 3, 2));

        mockMvc.perform(get("/api/movies/page")
                        .param("genre", "Драма").param("minRating", "8")
                        .param("page", "1").param("size", "2").param("sort", "price,desc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].title").value("Втеча з Шоушенка"))
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2));

        assertThat(pageable.getValue().getPageNumber()).isEqualTo(1);
        assertThat(pageable.getValue().getPageSize()).isEqualTo(2);
        assertThat(pageable.getValue().getSort()).isEqualTo(Sort.by(Sort.Direction.DESC, "price"));
    }

    @Test
    void page_withoutParams_usesDefaultPage0Size20() throws Exception {
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        when(movieService.findPage(eq(null), eq(null), pageable.capture()))
                .thenReturn(new PageDto<>(List.of(), 0, 20, 0, 0));

        mockMvc.perform(get("/api/movies/page"))
                .andExpect(status().isOk());

        assertThat(pageable.getValue().getPageNumber()).isZero();
        assertThat(pageable.getValue().getPageSize()).isEqualTo(20);
    }

    @Test
    void page_invalidSort_returns400() throws Exception {
        when(movieService.findPage(eq(null), eq(null), any(Pageable.class)))
                .thenThrow(new InvalidSortException("foo"));

        mockMvc.perform(get("/api/movies/page").param("sort", "foo,asc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Неможливо сортувати за полем 'foo'"));
    }

    @Test
    void list_nonNumericMinRating_returns400() throws Exception {
        mockMvc.perform(get("/api/movies").param("minRating", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Некоректне значення параметра 'minRating'"));
        verifyNoInteractions(movieService);
    }

    @Test
    void getOne_returnsDetail() throws Exception {
        when(movieService.findById(1L)).thenReturn(detail());

        mockMvc.perform(get("/api/movies/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.genre").value("Бойовик"))
                .andExpect(jsonPath("$.durationMinutes").value(136));
    }

    @Test
    void getOne_missing_returns404WithErrorBody() throws Exception {
        when(movieService.findById(999L)).thenThrow(new MovieNotFoundException(999L));

        mockMvc.perform(get("/api/movies/999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("Not Found"))
                .andExpect(jsonPath("$.message").value("Фільм з id=999 не знайдено"))
                .andExpect(jsonPath("$.details").isEmpty());
    }

    @Test
    void getOne_nonNumericId_returns400() throws Exception {
        mockMvc.perform(get("/api/movies/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Некоректне значення параметра 'id'"));
    }

    @Test
    void create_returns201() throws Exception {
        when(movieService.create(any(MovieRequest.class))).thenReturn(detail());

        mockMvc.perform(post("/api/movies")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(validRequest())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(1));
    }

    @Test
    void create_invalid_returns400WithDetails() throws Exception {
        // порожня назва, від'ємна ціна, рейтинг > 10, без режисера і жанру
        String invalid = """
                { "title": "", "price": -5, "rating": 11 }
                """;

        mockMvc.perform(post("/api/movies")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalid))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(jsonPath("$.message").value("Помилка валідації вхідних даних"))
                .andExpect(jsonPath("$.details").isArray())
                .andExpect(jsonPath("$.details.length()").value(5))
                .andExpect(jsonPath("$.details", hasItems(
                        "title: назва обов'язкова",
                        "price: ціна має бути додатною",
                        "rating: рейтинг не може бути більшим за 10")));
        verifyNoInteractions(movieService);
    }

    @Test
    void create_malformedJson_returns400() throws Exception {
        mockMvc.perform(post("/api/movies")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ bad json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Некоректне тіло запиту"));
    }

    @Test
    void update_returns200() throws Exception {
        when(movieService.update(eq(1L), any(MovieRequest.class))).thenReturn(detail());

        mockMvc.perform(put("/api/movies/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(validRequest())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Матриця"));
    }

    @Test
    void update_missing_returns404() throws Exception {
        when(movieService.update(eq(999L), any(MovieRequest.class)))
                .thenThrow(new MovieNotFoundException(999L));

        mockMvc.perform(put("/api/movies/999")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(validRequest())))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void update_invalid_returns400() throws Exception {
        mockMvc.perform(put("/api/movies/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"title\": \"\" }"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details").isArray());
        verifyNoInteractions(movieService);
    }

    @Test
    void delete_returns204() throws Exception {
        mockMvc.perform(delete("/api/movies/1"))
                .andExpect(status().isNoContent());
        verify(movieService).delete(1L);
    }

    @Test
    void delete_missing_returns404() throws Exception {
        doThrow(new MovieNotFoundException(999L)).when(movieService).delete(999L);

        mockMvc.perform(delete("/api/movies/999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Фільм з id=999 не знайдено"));
    }
}
