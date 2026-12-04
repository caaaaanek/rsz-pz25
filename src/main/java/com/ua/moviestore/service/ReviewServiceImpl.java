package com.ua.moviestore.service;

import com.ua.moviestore.domain.Review;
import com.ua.moviestore.exception.MovieNotFoundException;
import com.ua.moviestore.exception.ReviewNotFoundException;
import com.ua.moviestore.repository.MovieRepository;
import com.ua.moviestore.repository.ReviewRepository;
import com.ua.moviestore.service.mapper.ReviewMapper;
import com.ua.moviestore.web.dto.ReviewCardDto;
import com.ua.moviestore.web.dto.ReviewDetailDto;
import com.ua.moviestore.web.dto.ReviewRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
@Transactional(readOnly = true)
public class ReviewServiceImpl implements ReviewService {

    private final ReviewRepository repository;
    private final MovieRepository movieRepository;
    private final ReviewMapper mapper;

    public ReviewServiceImpl(ReviewRepository repository, MovieRepository movieRepository,
                             ReviewMapper mapper) {
        this.repository = repository;
        this.movieRepository = movieRepository;
        this.mapper = mapper;
    }

    @Override
    public List<ReviewCardDto> findAll(Long movieId) {
        List<Review> reviews = (movieId == null)
                ? repository.findAll()
                : repository.findByMovieId(movieId);
        return reviews.stream().map(mapper::toCard).toList();
    }

    @Override
    public ReviewDetailDto findById(Long id) {
        Review review = repository.findById(id)
                .orElseThrow(() -> new ReviewNotFoundException(id));
        return mapper.toDetail(review);
    }

    @Override
    @Transactional
    public ReviewDetailDto create(ReviewRequest request) {
        requireMovie(request.movieId());
        Review review = mapper.toDomain(request);
        review.setId(null);
        review.setCreatedAt(LocalDateTime.now());
        return mapper.toDetail(repository.save(review));
    }

    @Override
    @Transactional
    public ReviewDetailDto update(Long id, ReviewRequest request) {
        Review existing = repository.findById(id)
                .orElseThrow(() -> new ReviewNotFoundException(id));
        requireMovie(request.movieId());
        Review review = mapper.toDomain(request);
        review.setId(id);
        review.setCreatedAt(existing.getCreatedAt());   // дата створення не змінюється
        return mapper.toDetail(repository.save(review));
    }

    @Override
    @Transactional
    public void delete(Long id) {
        if (!repository.deleteById(id)) {
            throw new ReviewNotFoundException(id);
        }
    }

    // рецензію можна прив'язати лише до існуючого фільму, інакше 404
    private void requireMovie(Long movieId) {
        if (movieId == null || movieRepository.findById(movieId).isEmpty()) {
            throw new MovieNotFoundException(movieId);
        }
    }
}
