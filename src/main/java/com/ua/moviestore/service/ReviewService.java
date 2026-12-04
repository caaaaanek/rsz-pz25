package com.ua.moviestore.service;

import com.ua.moviestore.web.dto.ReviewCardDto;
import com.ua.moviestore.web.dto.ReviewDetailDto;
import com.ua.moviestore.web.dto.PageDto;
import com.ua.moviestore.web.dto.ReviewRequest;
import org.springframework.data.domain.Pageable;

import java.util.List;

public interface ReviewService {

    List<ReviewCardDto> findAll(Long movieId);

    PageDto<ReviewCardDto> findPage(Long movieId, Pageable pageable);

    ReviewDetailDto findById(Long id);

    ReviewDetailDto create(ReviewRequest request);

    ReviewDetailDto update(Long id, ReviewRequest request);

    void delete(Long id);
}
