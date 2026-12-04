package com.ua.moviestore.domain;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

// документ MongoDB: коротка реакція глядача на фільм (повні рецензії — Review у PostgreSQL)
@Document("comments")
@CompoundIndex(name = "movie_created_idx", def = "{'movieId': 1, 'createdAt': -1}")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class Comment {

    @Id
    private String id;

    private Long movieId;

    private String author;

    private int rating;

    private String text;

    private Instant createdAt;
}
