package com.ua.moviestore.service;

import com.ua.moviestore.domain.Movie;
import com.ua.moviestore.exception.MovieNotFoundException;
import com.ua.moviestore.repository.CommentRepository;
import com.ua.moviestore.repository.MovieRepository;
import com.ua.moviestore.service.mapper.MovieMapper;
import com.ua.moviestore.web.dto.MovieCardDto;
import com.ua.moviestore.web.dto.MovieDetailDto;
import com.ua.moviestore.web.dto.MovieRequest;
import com.ua.moviestore.web.dto.MovieReviewRatingDto;
import com.ua.moviestore.web.dto.PageDto;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;

@Service
@Transactional(readOnly = true)
public class MovieServiceImpl implements MovieService {

    private static final Set<String> SORTABLE = Set.of(
            "id", "title", "director", "price", "year", "durationMinutes", "genre", "rating");

    // запит до VIEW нативний — сортувати можна лише за полями, що збігаються з назвами колонок
    private static final Set<String> TOP_SORTABLE = Set.of("id", "title", "price", "rating");

    private final MovieRepository repository;
    private final CommentRepository commentRepository;
    private final MovieMapper mapper;

    public MovieServiceImpl(MovieRepository repository, CommentRepository commentRepository, MovieMapper mapper) {
        this.repository = repository;
        this.commentRepository = commentRepository;
        this.mapper = mapper;
    }

    @Override
    public List<MovieCardDto> findAll(String genre, Double minRating) {
        List<Movie> movies = (genre == null || genre.isBlank())
                ? repository.findAll()
                : repository.findByGenre(genre);
        return movies.stream()
                .filter(m -> minRating == null
                        || (m.getRating() != null && m.getRating() >= minRating))
                .map(mapper::toCard)
                .toList();
    }

    @Override
    public PageDto<MovieCardDto> findPage(String genre, Double minRating, Pageable pageable) {
        Pages.requireSortable(pageable, SORTABLE);
        String genreFilter = (genre == null || genre.isBlank()) ? null : genre;
        return Pages.toDto(repository.findPage(genreFilter, minRating, Pages.withStableOrder(pageable)),
                mapper::toCard);
    }

    @Override
    public PageDto<MovieCardDto> findTopRated(Pageable pageable) {
        Pages.requireSortable(pageable, TOP_SORTABLE);
        return Pages.toDto(repository.findTopRated(Pages.withStableOrder(pageable)), mapper::toCard);
    }

    @Override
    public MovieReviewRatingDto averageReviewRating(Long id) {
        repository.findById(id).orElseThrow(() -> new MovieNotFoundException(id));
        return new MovieReviewRatingDto(id, repository.averageReviewRating(id));
    }

    @Override
    public List<MovieCardDto> search(String query) {
        if (query == null || query.isBlank()) {
            return List.of();
        }
        return repository.search(query.trim()).stream().map(mapper::toCard).toList();
    }

    @Override
    public List<MovieCardDto> findSimilar(Long id, int limit) {
        repository.findById(id).orElseThrow(() -> new MovieNotFoundException(id));
        int safeLimit = Math.clamp(limit, 1, 20);
        return repository.findSimilar(id, safeLimit).stream().map(mapper::toCard).toList();
    }

    @Override
    public MovieDetailDto findById(Long id) {
        Movie movie = repository.findById(id)
                .orElseThrow(() -> new MovieNotFoundException(id));
        return mapper.toDetail(movie);
    }

    @Override
    @Transactional
    public MovieDetailDto create(MovieRequest request) {
        Movie movie = mapper.toDomain(request);
        movie.setId(null);
        return mapper.toDetail(repository.save(movie));
    }

    @Override
    @Transactional
    public MovieDetailDto update(Long id, MovieRequest request) {
        repository.findById(id).orElseThrow(() -> new MovieNotFoundException(id));
        Movie movie = mapper.toDomain(request);
        movie.setId(id);
        return mapper.toDetail(repository.save(movie));
    }

    @Override
    @Transactional
    public void delete(Long id) {
        if (!repository.deleteById(id)) {
            throw new MovieNotFoundException(id);
        }
        // рецензії видаляє каскад у PostgreSQL; коментарі в MongoDB прибираємо самі
        commentRepository.deleteByMovieId(id);
    }
}
