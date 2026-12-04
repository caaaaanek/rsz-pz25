package com.ua.moviestore.service;

import com.ua.moviestore.web.dto.CommentDto;
import com.ua.moviestore.web.dto.CommentRequest;

import java.util.List;

public interface CommentService {

    List<CommentDto> findByMovie(Long movieId);

    CommentDto create(Long movieId, CommentRequest request);

    CommentDto update(Long movieId, String commentId, CommentRequest request);

    void delete(Long movieId, String commentId);
}
