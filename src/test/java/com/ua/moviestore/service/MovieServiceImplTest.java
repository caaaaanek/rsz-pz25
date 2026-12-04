package com.ua.moviestore.service;

import com.ua.moviestore.domain.Movie;
import com.ua.moviestore.exception.InvalidSortException;
import com.ua.moviestore.exception.MovieNotFoundException;
import com.ua.moviestore.repository.CommentRepository;
import com.ua.moviestore.repository.MovieRepository;
import com.ua.moviestore.service.mapper.MovieMapper;
import com.ua.moviestore.web.dto.MovieCardDto;
import com.ua.moviestore.web.dto.MovieDetailDto;
import com.ua.moviestore.web.dto.MovieRequest;
import com.ua.moviestore.web.dto.MovieReviewRatingDto;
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
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MovieServiceImplTest {

    private final MovieRepository repository = mock(MovieRepository.class);
    private final CommentRepository commentRepository = mock(CommentRepository.class);
    private final MovieMapper mapper = new MovieMapper();
    private final MovieService service = new MovieServiceImpl(repository, commentRepository, mapper);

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
        Pageable stable = PageRequest.of(1, 2, Sort.by(Sort.Direction.DESC, "price").and(Sort.by("id")));
        when(repository.findPage(null, null, stable)).thenReturn(new PageImpl<>(
                List.of(movie(3L, "Третій", "Драма", 7.0), movie(4L, "Четвертий", "Драма", 8.0)),
                stable, 5));

        PageDto<MovieCardDto> page = service.findPage(null, null, pageable);

        assertThat(page.content()).extracting(MovieCardDto::title).containsExactly("Третій", "Четвертий");
        assertThat(page.page()).isEqualTo(1);
        assertThat(page.size()).isEqualTo(2);
        assertThat(page.totalElements()).isEqualTo(5);
        assertThat(page.totalPages()).isEqualTo(3);
    }

    @Test
    void findPage_blankGenre_isPassedAsNoFilter() {
        Pageable byId = PageRequest.of(0, 20, Sort.by("id"));
        when(repository.findPage(null, 8.0, byId)).thenReturn(new PageImpl<>(List.of(), byId, 0));

        service.findPage("  ", 8.0, PageRequest.of(0, 20));

        verify(repository).findPage(null, 8.0, byId);
    }

    @Test
    void findPage_withoutSort_ordersById() {
        Pageable byId = PageRequest.of(0, 5, Sort.by("id"));
        when(repository.findPage(null, null, byId)).thenReturn(new PageImpl<>(List.of(), byId, 0));

        service.findPage(null, null, PageRequest.of(0, 5));

        verify(repository).findPage(null, null, byId);
    }

    @Test
    void findPage_keepsExplicitIdSortAsIs() {
        Pageable byIdDesc = PageRequest.of(0, 5, Sort.by(Sort.Direction.DESC, "id"));
        when(repository.findPage(null, null, byIdDesc)).thenReturn(new PageImpl<>(List.of(), byIdDesc, 0));

        service.findPage(null, null, byIdDesc);

        verify(repository).findPage(null, null, byIdDesc);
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
    void findTopRated_mapsViewRowsToCards() {
        Pageable pageable = PageRequest.of(0, 2, Sort.by(Sort.Direction.DESC, "rating"));
        Pageable stable = PageRequest.of(0, 2, Sort.by(Sort.Direction.DESC, "rating").and(Sort.by("id")));
        when(repository.findTopRated(stable)).thenReturn(new PageImpl<>(
                List.of(movie(9L, "Втеча з Шоушенка", "Драма", 9.3), movie(8L, "Хрещений батько", "Кримінал", 9.2)),
                stable, 16));

        PageDto<MovieCardDto> page = service.findTopRated(pageable);

        assertThat(page.content()).extracting(MovieCardDto::rating).containsExactly(9.3, 9.2);
        assertThat(page.totalElements()).isEqualTo(16);
        assertThat(page.totalPages()).isEqualTo(8);
    }

    @Test
    void findTopRated_sortByNonColumnProperty_throws() {
        // запит до VIEW нативний: year зберігається в колонці release_year, тож сортувати за ним не можна
        Pageable pageable = PageRequest.of(0, 20, Sort.by("year"));

        assertThatThrownBy(() -> service.findTopRated(pageable))
                .isInstanceOf(InvalidSortException.class);
        verifyNoInteractions(repository);
    }

    @Test
    void averageReviewRating_returnsFunctionResult() {
        when(repository.findById(1L)).thenReturn(Optional.of(movie(1L, "Тіні", "Драма", 7.7)));
        when(repository.averageReviewRating(1L)).thenReturn(9.0);

        MovieReviewRatingDto result = service.averageReviewRating(1L);

        assertThat(result).isEqualTo(new MovieReviewRatingDto(1L, 9.0));
    }

    @Test
    void averageReviewRating_missingMovie_throwsWithoutCallingFunction() {
        when(repository.findById(999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.averageReviewRating(999L))
                .isInstanceOf(MovieNotFoundException.class);
        verify(repository, never()).averageReviewRating(any());
    }

    @Test
    void search_blankQuery_returnsEmptyWithoutQuery() {
        assertThat(service.search("   ")).isEmpty();
        assertThat(service.search(null)).isEmpty();
        verifyNoInteractions(repository);
    }

    @Test
    void search_trimsQueryAndMapsInRepositoryOrder() {
        when(repository.search("нолан")).thenReturn(List.of(
                movie(6L, "Початок", "Наукова фантастика", 8.8),
                movie(2L, "Інтерстеллар", "Наукова фантастика", 8.7)));

        List<MovieCardDto> found = service.search("  нолан ");

        assertThat(found).extracting(MovieCardDto::title).containsExactly("Початок", "Інтерстеллар");
    }

    @Test
    void findSimilar_missingMovie_throws() {
        when(repository.findById(999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.findSimilar(999L, 5))
                .isInstanceOf(MovieNotFoundException.class);
        verify(repository, never()).findSimilar(any(), anyInt());
    }

    @Test
    void findSimilar_clampsLimitTo1to20() {
        when(repository.findById(1L)).thenReturn(Optional.of(movie(1L, "Тіні", "Драма", 7.7)));

        service.findSimilar(1L, 1000);
        service.findSimilar(1L, 0);

        verify(repository).findSimilar(1L, 20);
        verify(repository).findSimilar(1L, 1);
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
        verify(commentRepository).deleteByMovieId(1L);
    }

    @Test
    void delete_missing_throws() {
        when(repository.deleteById(999L)).thenReturn(false);

        assertThatThrownBy(() -> service.delete(999L))
                .isInstanceOf(MovieNotFoundException.class);
        verify(commentRepository, never()).deleteByMovieId(any());
    }
}
