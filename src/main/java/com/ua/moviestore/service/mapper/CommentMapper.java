package com.ua.moviestore.service.mapper;

import com.ua.moviestore.domain.Comment;
import com.ua.moviestore.web.dto.CommentDto;
import com.ua.moviestore.web.dto.CommentRequest;
import org.springframework.stereotype.Component;

@Component
public class CommentMapper {

    public CommentDto toDto(Comment c) {
        return new CommentDto(c.getId(), c.getMovieId(), c.getAuthor(), c.getRating(),
                c.getText(), c.getCreatedAt());
    }

    public Comment toDomain(Long movieId, CommentRequest r) {
        Comment c = new Comment();
        c.setMovieId(movieId);
        c.setAuthor(r.author());
        c.setRating(r.rating());
        c.setText(r.text());
        return c;   // id і createdAt не встановлюємо тут
    }
}
