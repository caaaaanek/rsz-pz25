package com.ua.moviestore.service;

import com.ua.moviestore.domain.Comment;
import com.ua.moviestore.exception.CommentNotFoundException;
import com.ua.moviestore.exception.MovieNotFoundException;
import com.ua.moviestore.repository.CommentRepository;
import com.ua.moviestore.repository.MovieRepository;
import com.ua.moviestore.service.mapper.CommentMapper;
import com.ua.moviestore.web.dto.CommentDto;
import com.ua.moviestore.web.dto.CommentRequest;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Service
public class CommentServiceImpl implements CommentService {

    private final CommentRepository repository;

    private final MovieRepository movieRepository;

    private final CommentMapper mapper;

    public CommentServiceImpl(CommentRepository repository, MovieRepository movieRepository,
                              CommentMapper mapper) {
        this.repository = repository;
        this.movieRepository = movieRepository;
        this.mapper = mapper;
    }

    @Override
    public List<CommentDto> findByMovie(Long movieId) {
        requireMovie(movieId);
        return repository.findByMovieId(movieId).stream().map(mapper::toDto).toList();
    }

    @Override
    public CommentDto create(Long movieId, CommentRequest request) {
        requireMovie(movieId);
        Comment comment = mapper.toDomain(movieId, request);
        // Mongo зберігає час з точністю до мілісекунд — обрізаємо, щоб POST і GET повертали те саме
        comment.setCreatedAt(Instant.now().truncatedTo(ChronoUnit.MILLIS));
        return mapper.toDto(repository.save(comment));
    }

    @Override
    public CommentDto update(Long movieId, String commentId, CommentRequest request) {
        Comment comment = findOwn(movieId, commentId);
        comment.setAuthor(request.author());
        comment.setRating(request.rating());
        comment.setText(request.text());
        return mapper.toDto(repository.save(comment));   // id, movieId і createdAt лишаються
    }

    @Override
    public void delete(Long movieId, String commentId) {
        repository.deleteById(findOwn(movieId, commentId).getId());
    }

    // коментар має належати саме цьому фільму — інакше 404, як і для неіснуючого
    private Comment findOwn(Long movieId, String commentId) {
        return repository.findById(commentId)
                .filter(c -> movieId.equals(c.getMovieId()))
                .orElseThrow(() -> new CommentNotFoundException(commentId));
    }

    // зовнішнього ключа між PostgreSQL і MongoDB немає — узгодженість перевіряє застосунок
    private void requireMovie(Long movieId) {
        if (movieRepository.findById(movieId).isEmpty()) {
            throw new MovieNotFoundException(movieId);
        }
    }
}
