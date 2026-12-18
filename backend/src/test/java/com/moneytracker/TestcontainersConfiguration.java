package com.moneytracker;

import org.springframework.test.context.DynamicPropertyRegistry;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * Runs a real Postgres in Docker for tests, so Flyway and SQL behave exactly as in production. One container is
 * shared by every test class and stopped when the JVM exits.
 */
public final class TestcontainersConfiguration {

    static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>(DockerImageName.parse("postgres:17-alpine"));

    private TestcontainersConfiguration() {
    }

    static synchronized void start() {
        if (!POSTGRES.isRunning()) {
            POSTGRES.start();
        }
    }

    static void register(DynamicPropertyRegistry registry) {
        start();
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }
}
