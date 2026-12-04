package com.ua.moviestore;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

// справжній PostgreSQL (з pgvector — його потребують міграції) у контейнері; один на весь прогін
@TestConfiguration(proxyBeanMethods = false)
public class PostgresContainerConfiguration {

    // asCompatibleSubstituteFor — образ pgvector сумісний з офіційним postgres
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>(
            DockerImageName.parse("pgvector/pgvector:pg16").asCompatibleSubstituteFor("postgres"));

    @Bean
    @ServiceConnection
    PostgreSQLContainer<?> postgresContainer() {
        return POSTGRES;
    }
}
