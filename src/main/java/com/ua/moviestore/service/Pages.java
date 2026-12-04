package com.ua.moviestore.service;

import com.ua.moviestore.exception.InvalidSortException;
import com.ua.moviestore.web.dto.PageDto;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.Set;
import java.util.function.Function;

// спільне для пагінованих методів сервісів: перевірка ?sort= і мапінг Page<T> у власний PageDto
final class Pages {

    private Pages() {
    }

    static void requireSortable(Pageable pageable, Set<String> allowed) {
        pageable.getSort().forEach(order -> {
            if (!allowed.contains(order.getProperty())) {
                throw new InvalidSortException(order.getProperty());
            }
        });
    }

    // id — останнім полем сортування: без нього порядок рядків з однаковими значеннями (або без ?sort=)
    // у PostgreSQL не визначений, і сусідні сторінки можуть повторювати чи пропускати записи
    static Pageable withStableOrder(Pageable pageable) {
        if (pageable.getSort().getOrderFor("id") != null) {
            return pageable;
        }
        return PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(),
                pageable.getSort().and(Sort.by("id")));
    }

    static <E, D> PageDto<D> toDto(Page<E> page, Function<E, D> mapper) {
        return new PageDto<>(page.getContent().stream().map(mapper).toList(), page.getNumber(),
                page.getSize(), page.getTotalElements(), page.getTotalPages());
    }
}
