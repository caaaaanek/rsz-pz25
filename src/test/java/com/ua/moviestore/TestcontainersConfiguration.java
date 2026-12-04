package com.ua.moviestore;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.testcontainers.containers.MongoDBContainer;

// для @SpringBootTest: справжні PostgreSQL і MongoDB; @ServiceConnection сам прокидає параметри підключення.
// Контейнери статичні — по одному на весь прогін, навіть якщо тестові класи піднімають різні контексти Spring.
@TestConfiguration(proxyBeanMethods = false)
@Import(PostgresContainerConfiguration.class)
public class TestcontainersConfiguration {

    private static final MongoDBContainer MONGO = new MongoDBContainer("mongo:7");

    @Bean
    @ServiceConnection
    MongoDBContainer mongoContainer() {
        return MONGO;
    }
}
