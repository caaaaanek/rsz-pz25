package com.ua.moviestore.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ua.moviestore.exception.CommentNotFoundException;
import com.ua.moviestore.exception.MovieNotFoundException;
import com.ua.moviestore.service.CommentService;
import com.ua.moviestore.web.dto.CommentDto;
import com.ua.moviestore.web.dto.CommentRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;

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

@WebMvcTest(CommentController.class)
class CommentControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private CommentService commentService;

    private CommentDto dto() {
        return new CommentDto("665f1c", 1L, "Олена К.", 5, "Неймовірно!", Instant.parse("2026-11-20T10:00:00Z"));
    }

    @Test
    void list_returnsComments() throws Exception {
        when(commentService.findByMovie(1L)).thenReturn(List.of(dto()));

        mockMvc.perform(get("/api/movies/1/comments"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value("665f1c"))
                .andExpect(jsonPath("$[0].movieId").value(1))
                .andExpect(jsonPath("$[0].createdAt").value("2026-11-20T10:00:00Z"));
    }

    @Test
    void list_missingMovie_returns404() throws Exception {
        when(commentService.findByMovie(999L)).thenThrow(new MovieNotFoundException(999L));

        mockMvc.perform(get("/api/movies/999/comments"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Фільм з id=999 не знайдено"));
    }

    @Test
    void create_returns201() throws Exception {
        when(commentService.create(eq(1L), any(CommentRequest.class))).thenReturn(dto());

        mockMvc.perform(post("/api/movies/1/comments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CommentRequest("Олена К.", 5, "Неймовірно!"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value("665f1c"));
    }

    @Test
    void create_invalid_returns400WithDetails() throws Exception {
        mockMvc.perform(post("/api/movies/1/comments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"author\": \"\", \"rating\": 6 }"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details.length()").value(3))
                .andExpect(jsonPath("$.details", hasItems(
                        "rating: оцінка має бути від 1 до 5", "text: текст обов'язковий")));
        verifyNoInteractions(commentService);
    }

    @Test
    void create_missingMovie_returns404() throws Exception {
        when(commentService.create(eq(999L), any(CommentRequest.class))).thenThrow(new MovieNotFoundException(999L));

        mockMvc.perform(post("/api/movies/999/comments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CommentRequest("А", 5, "Текст"))))
                .andExpect(status().isNotFound());
    }

    @Test
    void update_returns200() throws Exception {
        when(commentService.update(eq(1L), eq("665f1c"), any(CommentRequest.class))).thenReturn(dto());

        mockMvc.perform(put("/api/movies/1/comments/665f1c")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CommentRequest("Олена К.", 5, "Неймовірно!"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value("665f1c"));
    }

    @Test
    void update_invalid_returns400() throws Exception {
        mockMvc.perform(put("/api/movies/1/comments/665f1c")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"author\": \"А\", \"rating\": 0, \"text\": \"Т\" }"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details[0]").value("rating: оцінка має бути від 1 до 5"));
        verifyNoInteractions(commentService);
    }

    @Test
    void update_missing_returns404() throws Exception {
        when(commentService.update(eq(1L), eq("zzz"), any(CommentRequest.class)))
                .thenThrow(new CommentNotFoundException("zzz"));

        mockMvc.perform(put("/api/movies/1/comments/zzz")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CommentRequest("А", 5, "Текст"))))
                .andExpect(status().isNotFound());
    }

    @Test
    void delete_returns204() throws Exception {
        mockMvc.perform(delete("/api/movies/1/comments/665f1c"))
                .andExpect(status().isNoContent());
        verify(commentService).delete(1L, "665f1c");
    }

    @Test
    void delete_missing_returns404() throws Exception {
        doThrow(new CommentNotFoundException("zzz")).when(commentService).delete(1L, "zzz");

        mockMvc.perform(delete("/api/movies/1/comments/zzz"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Коментар з id=zzz не знайдено"));
    }
}
