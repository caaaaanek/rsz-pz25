package com.ua.moviestore.service;

import com.ua.moviestore.domain.Comment;
import com.ua.moviestore.domain.Movie;
import com.ua.moviestore.exception.CommentNotFoundException;
import com.ua.moviestore.exception.MovieNotFoundException;
import com.ua.moviestore.repository.CommentRepository;
import com.ua.moviestore.repository.MovieRepository;
import com.ua.moviestore.service.mapper.CommentMapper;
import com.ua.moviestore.web.dto.CommentDto;
import com.ua.moviestore.web.dto.CommentRequest;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CommentServiceImplTest {

    private static final Instant CREATED = Instant.parse("2026-11-20T10:00:00Z");

    private final CommentRepository repository = mock(CommentRepository.class);
    private final MovieRepository movieRepository = mock(MovieRepository.class);
    private final CommentService service =
            new CommentServiceImpl(repository, movieRepository, new CommentMapper());

    private Comment comment(String id, Long movieId) {
        return new Comment(id, movieId, "Олена К.", 5, "Неймовірно!", CREATED);
    }

    private void movieExists(Long id) {
        when(movieRepository.findById(id)).thenReturn(Optional.of(new Movie()));
    }

    @Test
    void findByMovie_mapsCommentsInRepositoryOrder() {
        movieExists(1L);
        when(repository.findByMovieId(1L)).thenReturn(List.of(comment("b", 1L), comment("a", 1L)));

        List<CommentDto> comments = service.findByMovie(1L);

        assertThat(comments).extracting(CommentDto::id).containsExactly("b", "a");
    }

    @Test
    void findByMovie_missingMovie_throws() {
        when(movieRepository.findById(999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.findByMovie(999L))
                .isInstanceOf(MovieNotFoundException.class);
        verify(repository, never()).findByMovieId(any());
    }

    @Test
    void create_setsMovieIdAndCreatedAtTruncatedToMillis() {
        movieExists(1L);
        ArgumentCaptor<Comment> saved = ArgumentCaptor.forClass(Comment.class);
        when(repository.save(saved.capture())).thenAnswer(inv -> {
            Comment c = inv.getArgument(0);
            c.setId("abc");
            return c;
        });
        Instant before = Instant.now().truncatedTo(ChronoUnit.MILLIS);

        CommentDto created = service.create(1L, new CommentRequest("Богдан Р.", 4, "Варто подивитися"));

        assertThat(created.id()).isEqualTo("abc");
        assertThat(created.movieId()).isEqualTo(1L);
        assertThat(created.createdAt()).isBetween(before, Instant.now());
        assertThat(created.createdAt().getNano() % 1_000_000).isZero();
    }

    @Test
    void create_missingMovie_throwsAndDoesNotSave() {
        when(movieRepository.findById(999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.create(999L, new CommentRequest("А", 5, "Текст")))
                .isInstanceOf(MovieNotFoundException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void update_changesTextFieldsAndKeepsIdMovieAndCreatedAt() {
        when(repository.findById("a")).thenReturn(Optional.of(comment("a", 1L)));
        when(repository.save(any(Comment.class))).thenAnswer(inv -> inv.getArgument(0));

        CommentDto updated = service.update(1L, "a", new CommentRequest("Богдан Р.", 3, "Передумав"));

        assertThat(updated.id()).isEqualTo("a");
        assertThat(updated.movieId()).isEqualTo(1L);
        assertThat(updated.createdAt()).isEqualTo(CREATED);
        assertThat(updated.author()).isEqualTo("Богдан Р.");
        assertThat(updated.rating()).isEqualTo(3);
        assertThat(updated.text()).isEqualTo("Передумав");
    }

    @Test
    void update_commentOfAnotherMovie_throwsAndDoesNotSave() {
        when(repository.findById("a")).thenReturn(Optional.of(comment("a", 2L)));

        assertThatThrownBy(() -> service.update(1L, "a", new CommentRequest("А", 5, "Текст")))
                .isInstanceOf(CommentNotFoundException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void delete_commentOfThisMovie_deletes() {
        when(repository.findById("a")).thenReturn(Optional.of(comment("a", 1L)));

        service.delete(1L, "a");

        verify(repository).deleteById("a");
    }

    @Test
    void delete_commentOfAnotherMovie_throwsNotFound() {
        when(repository.findById("a")).thenReturn(Optional.of(comment("a", 2L)));

        assertThatThrownBy(() -> service.delete(1L, "a"))
                .isInstanceOf(CommentNotFoundException.class);
        verify(repository, never()).deleteById(any());
    }

    @Test
    void delete_missingComment_throws() {
        when(repository.findById("zzz")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.delete(1L, "zzz"))
                .isInstanceOf(CommentNotFoundException.class)
                .hasMessage("Коментар з id=zzz не знайдено");
    }
}
