package com.ua.moviestore.service;

import com.ua.moviestore.web.dto.MovieCardDto;
import com.ua.moviestore.web.dto.MovieDetailDto;
import com.ua.moviestore.web.dto.MovieRequest;
import com.ua.moviestore.web.dto.MovieReviewRatingDto;
import com.ua.moviestore.web.dto.PageDto;
import org.springframework.data.domain.Pageable;

import java.util.List;

public interface MovieService {

    List<MovieCardDto> findAll(String genre, Double minRating);

    PageDto<MovieCardDto> findPage(String genre, Double minRating, Pageable pageable);

    PageDto<MovieCardDto> findTopRated(Pageable pageable);

    MovieReviewRatingDto averageReviewRating(Long id);

    List<MovieCardDto> search(String query);

    List<MovieCardDto> findSimilar(Long id, int limit);

    MovieDetailDto findById(Long id);

    MovieDetailDto create(MovieRequest request);

    MovieDetailDto update(Long id, MovieRequest request);

    void delete(Long id);
}
