package com.ua.moviestore.web;

import com.ua.moviestore.service.CommentService;
import com.ua.moviestore.web.dto.CommentDto;
import com.ua.moviestore.web.dto.CommentRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

// під-ресурс фільму: коментарі живуть у MongoDB, фільм — у PostgreSQL
@RestController
@RequestMapping("/api/movies/{movieId}/comments")
public class CommentController {

    private final CommentService commentService;

    public CommentController(CommentService commentService) {
        this.commentService = commentService;
    }

    @GetMapping
    public List<CommentDto> list(@PathVariable Long movieId) {
        return commentService.findByMovie(movieId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CommentDto create(@PathVariable Long movieId, @Valid @RequestBody CommentRequest request) {
        return commentService.create(movieId, request);
    }

    @PutMapping("/{commentId}")
    public CommentDto update(@PathVariable Long movieId, @PathVariable String commentId,
                             @Valid @RequestBody CommentRequest request) {
        return commentService.update(movieId, commentId, request);
    }

    @DeleteMapping("/{commentId}")
    public ResponseEntity<Void> delete(@PathVariable Long movieId, @PathVariable String commentId) {
        commentService.delete(movieId, commentId);
        return ResponseEntity.noContent().build();
    }
}
