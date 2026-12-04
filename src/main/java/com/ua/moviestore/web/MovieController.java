package com.ua.moviestore.web;

import com.ua.moviestore.service.MovieService;
import com.ua.moviestore.web.dto.MovieCardDto;
import com.ua.moviestore.web.dto.MovieDetailDto;
import com.ua.moviestore.web.dto.MovieRequest;
import com.ua.moviestore.web.dto.MovieReviewRatingDto;
import com.ua.moviestore.web.dto.PageDto;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/movies")
public class MovieController {

    private final MovieService movieService;

    public MovieController(MovieService movieService) {
        this.movieService = movieService;
    }

    @GetMapping
    public List<MovieCardDto> list(@RequestParam(required = false) String genre,
                                   @RequestParam(required = false) Double minRating) {
        return movieService.findAll(genre, minRating);
    }

    // ?page= (з 0), ?size= (типово 20, максимум 100), ?sort=поле,asc|desc
    @GetMapping("/page")
    public PageDto<MovieCardDto> page(@RequestParam(required = false) String genre,
                                      @RequestParam(required = false) Double minRating,
                                      Pageable pageable) {
        return movieService.findPage(genre, minRating, pageable);
    }

    // сторінка з VIEW top_rated_movies (rating >= 8); за замовчуванням — найвищий рейтинг спершу
    @GetMapping("/top")
    public PageDto<MovieCardDto> top(@PageableDefault(sort = "rating", direction = Sort.Direction.DESC)
                                     Pageable pageable) {
        return movieService.findTopRated(pageable);
    }

    // повнотекстовий пошук; маршрут /search оголошено перед /{id}
    @GetMapping("/search")
    public List<MovieCardDto> search(@RequestParam String q) {
        return movieService.search(q);
    }

    @GetMapping("/{id}/similar")
    public List<MovieCardDto> similar(@PathVariable Long id, @RequestParam(defaultValue = "5") int limit) {
        return movieService.findSimilar(id, limit);
    }

    @GetMapping("/{id}/average-review-rating")
    public MovieReviewRatingDto averageReviewRating(@PathVariable Long id) {
        return movieService.averageReviewRating(id);
    }

    @GetMapping("/{id}")
    public MovieDetailDto getOne(@PathVariable Long id) {
        return movieService.findById(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public MovieDetailDto create(@Valid @RequestBody MovieRequest request) {
        return movieService.create(request);
    }

    @PutMapping("/{id}")
    public MovieDetailDto update(@PathVariable Long id, @Valid @RequestBody MovieRequest request) {
        return movieService.update(id, request);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        movieService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
