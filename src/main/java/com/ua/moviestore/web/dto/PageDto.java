package com.ua.moviestore.web.dto;

import java.util.List;

// власний вузький контракт сторінки — назовні не віддаємо Spring-тип Page цілком
public record PageDto<T>(List<T> content, int page, int size, long totalElements, int totalPages) {
}
