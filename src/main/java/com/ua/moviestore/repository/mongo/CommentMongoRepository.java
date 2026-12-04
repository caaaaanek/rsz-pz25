package com.ua.moviestore.repository.mongo;

import com.ua.moviestore.domain.Comment;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface CommentMongoRepository extends MongoRepository<Comment, String> {

    List<Comment> findByMovieIdOrderByCreatedAtDesc(Long movieId);

    long deleteByMovieId(Long movieId);
}
