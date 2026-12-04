package com.ua.moviestore.repository;

import com.ua.moviestore.domain.Comment;

import java.util.List;
import java.util.Optional;

public interface CommentRepository {

    List<Comment> findByMovieId(Long movieId);

    Optional<Comment> findById(String id);

    Comment save(Comment comment);

    void deleteById(String id);

    long deleteByMovieId(Long movieId);

    void deleteAll();
}
