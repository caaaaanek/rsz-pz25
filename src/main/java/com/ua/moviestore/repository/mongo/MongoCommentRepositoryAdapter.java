package com.ua.moviestore.repository.mongo;

import com.ua.moviestore.domain.Comment;
import com.ua.moviestore.repository.CommentRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

// адаптер: реалізує наш CommentRepository поверх Spring Data MongoDB — сервіс про Mongo не знає
@Repository
public class MongoCommentRepositoryAdapter implements CommentRepository {

    private final CommentMongoRepository mongo;

    public MongoCommentRepositoryAdapter(CommentMongoRepository mongo) {
        this.mongo = mongo;
    }

    @Override
    public List<Comment> findByMovieId(Long movieId) {
        return mongo.findByMovieIdOrderByCreatedAtDesc(movieId);
    }

    @Override
    public Optional<Comment> findById(String id) {
        return mongo.findById(id);
    }

    @Override
    public Comment save(Comment comment) {
        return mongo.save(comment);
    }

    @Override
    public void deleteById(String id) {
        mongo.deleteById(id);
    }

    @Override
    public long deleteByMovieId(Long movieId) {
        return mongo.deleteByMovieId(movieId);
    }

    @Override
    public void deleteAll() {
        mongo.deleteAll();
    }
}
