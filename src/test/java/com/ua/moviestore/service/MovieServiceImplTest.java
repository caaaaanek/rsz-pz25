package com.ua.moviestore.service;

import com.ua.moviestore.domain.Movie;
import com.ua.moviestore.exception.InvalidSortException;
import com.ua.moviestore.exception.MovieNotFoundException;
import com.ua.moviestore.repository.MovieRepository;
import com.ua.moviestore.service.mapper.MovieMapper;
import com.ua.moviestore.web.dto.MovieCardDto;
import com.ua.moviestore.web.dto.MovieDetailDto;
import com.ua.moviestore.web.dto.MovieRequest;
import com.ua.moviestore.web.dto.PageDto;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MovieServiceImplTest {

    private final MovieRepository repository = mock(MovieRepository.class);
    private final MovieMapper mapper = new MovieMapper();
    private final MovieService service = new MovieServiceImpl(repository, mapper);

    private Movie movie(Long id, String title, String genre, Double rating) {
        return new Movie(id, title, "Режисер", new BigDecimal("150.00"), 2020, 120,
                "/posters/x.jpg", "Опис", genre, rating);
    }

    private MovieRequest request() {
        return new MovieRequest("Памфір", "Дмитро Сухолиткий-Собчук", new BigDecimal("159.00"),
                2022, 102, "/posters/pamfir.jpg", "Опис", "Трилер", 7.4);
    }

    @Test
    void findAll_withoutFilters_returnsAllAsCards() {
        when(repository.findAll()).thenReturn(List.of(
                movie(1L, "Матриця", "Бойовик", 8.7),
                movie(2L, "Памфір", "Трилер", 7.4)));

        List<MovieCardDto> cards = service.findAll(null, null);

        assertThat(cards).extracting(MovieCardDto::title).containsExactly("Матриця", "Памфір");
    }

    @Test
    void findAll_withGenre_usesRepositoryFilter() {
        when(repository.findByGenre("Драма")).thenReturn(List.of(movie(1L, "Тіні", "Драма", 7.7)));

        List<MovieCardDto> cards = service.findAll("Драма", null);

        assertThat(cards).hasSize(1);
        verify(repository).findByGenre("Драма");
        verify(repository, never()).findAll();
    }

    @Test
    void findAll_withMinRating_keepsOnlyRatedAtLeastMin() {
        when(repository.findAll()).thenReturn(List.of(
                movie(1L, "Матриця", "Бойовик", 8.7),
                movie(2L, "Памфір", "Трилер", 7.4),
                movie(3L, "Без рейтингу", "Драма", null),
                movie(4L, "Рівно межа", "Драма", 8.0)));

        List<MovieCardDto> cards = service.findAll(null, 8.0);

        assertThat(cards).extracting(MovieCardDto::title).containsExactlyInAnyOrder("Матриця", "Рівно межа");
    }

    @Test
    void findAll_withGenreAndMinRating_combinesFilters() {
        when(repository.findByGenre("Бойовик")).thenReturn(List.of(
                movie(1L, "Матриця", "Бойовик", 8.7),
                movie(2L, "Слабкий бойовик", "Бойовик", 5.0)));

        List<MovieCardDto> cards = service.findAll("Бойовик", 8.0);

        assertThat(cards).extracting(MovieCardDto::title).containsExactly("Матриця");
    }

    @Test
    void findPage_mapsContentAndPageMetadata() {
        Pageable pageable = PageRequest.of(1, 2, Sort.by(Sort.Direction.DESC, "price"));
        when(repository.findPage(null, null, pageable)).thenReturn(new PageImpl<>(
                List.of(movie(3L, "Третій", "Драма", 7.0), movie(4L, "Четвертий", "Драма", 8.0)),
                pageable, 5));

        PageDto<MovieCardDto> page = service.findPage(null, null, pageable);

        assertThat(page.content()).extracting(MovieCardDto::title).containsExactly("Третій", "Четвертий");
        assertThat(page.page()).isEqualTo(1);
        assertThat(page.size()).isEqualTo(2);
        assertThat(page.totalElements()).isEqualTo(5);
        assertThat(page.totalPages()).isEqualTo(3);
    }

    @Test
    void findPage_blankGenre_isPassedAsNoFilter() {
        Pageable pageable = PageRequest.of(0, 20);
        when(repository.findPage(null, 8.0, pageable)).thenReturn(new PageImpl<>(List.of(), pageable, 0));

        service.findPage("  ", 8.0, pageable);

        verify(repository).findPage(null, 8.0, pageable);
    }

    @Test
    void findPage_unknownSortProperty_throwsWithoutQuery() {
        Pageable pageable = PageRequest.of(0, 20, Sort.by("foo"));

        assertThatThrownBy(() -> service.findPage(null, null, pageable))
                .isInstanceOf(InvalidSortException.class)
                .hasMessage("Неможливо сортувати за полем 'foo'");
        verifyNoInteractions(repository);
    }

    @Test
    void findById_returnsDetail() {
        when(repository.findById(1L)).thenReturn(Optional.of(movie(1L, "Матриця", "Бойовик", 8.7)));

        MovieDetailDto detail = service.findById(1L);

        assertThat(detail.id()).isEqualTo(1L);
        assertThat(detail.title()).isEqualTo("Матриця");
        assertThat(detail.genre()).isEqualTo("Бойовик");
        assertThat(detail.rating()).isEqualTo(8.7);
    }

    @Test
    void findById_throwsWhenNotFound() {
        when(repository.findById(999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.findById(999L))
                .isInstanceOf(MovieNotFoundException.class)
                .hasMessage("Фільм з id=999 не знайдено");
    }

    @Test
    void create_savesWithoutIdAndReturnsAssignedId() {
        ArgumentCaptor<Movie> saved = ArgumentCaptor.forClass(Movie.class);
        when(repository.save(saved.capture())).thenAnswer(inv -> {
            Movie m = inv.getArgument(0);
            m.setId(6L);
            return m;
        });

        MovieDetailDto created = service.create(request());

        assertThat(created.id()).isEqualTo(6L);
        assertThat(created.title()).isEqualTo("Памфір");
        assertThat(saved.getValue().getTitle()).isEqualTo("Памфір");
    }

    @Test
    void update_existing_keepsIdFromPath() {
        when(repository.findById(1L)).thenReturn(Optional.of(movie(1L, "Старе", "Драма", 7.0)));
        when(repository.save(any(Movie.class))).thenAnswer(inv -> inv.getArgument(0));

        MovieDetailDto updated = service.update(1L, request());

        assertThat(updated.id()).isEqualTo(1L);
        assertThat(updated.title()).isEqualTo("Памфір");
    }

    @Test
    void update_missing_throwsAndDoesNotSave() {
        when(repository.findById(999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.update(999L, request()))
                .isInstanceOf(MovieNotFoundException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void delete_existing_callsRepository() {
        when(repository.deleteById(1L)).thenReturn(true);

        service.delete(1L);

        verify(repository).deleteById(1L);
    }

    @Test
    void delete_missing_throws() {
        when(repository.deleteById(999L)).thenReturn(false);

        assertThatThrownBy(() -> service.delete(999L))
                .isInstanceOf(MovieNotFoundException.class);
    }
}
