package com.ua.moviestore.service.mapper;

import com.ua.moviestore.domain.Review;
import com.ua.moviestore.web.dto.ReviewCardDto;
import com.ua.moviestore.web.dto.ReviewDetailDto;
import com.ua.moviestore.web.dto.ReviewRequest;
import org.springframework.stereotype.Component;

@Component
public class ReviewMapper {

    public ReviewCardDto toCard(Review r) {
        String movieTitle = r.getMovie() == null ? null : r.getMovie().getTitle();
        return new ReviewCardDto(r.getId(), r.getMovieId(), movieTitle, r.getAuthor(),
                r.getRating(), r.getTitle());
    }

    public ReviewDetailDto toDetail(Review r) {
        return new ReviewDetailDto(r.getId(), r.getMovieId(), r.getAuthor(), r.getRating(),
                r.getTitle(), r.getText(), r.getCreatedAt());
    }

    public Review toDomain(ReviewRequest req) {
        Review r = new Review();
        r.setMovieId(req.movieId());
        r.setAuthor(req.author());
        r.setRating(req.rating());
        r.setTitle(req.title());
        r.setText(req.text());
        return r;   // id і createdAt не встановлюємо тут
    }
}
