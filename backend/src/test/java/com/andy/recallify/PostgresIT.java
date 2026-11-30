package com.andy.recallify;

import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.containers.PostgreSQLContainer;

/**
 * Base class for integration tests: one real Postgres 17 (same major version as prod and Compose)
 * shared by every IT in the JVM. Spring Boot points the datasource at it, Flyway builds the schema
 * from the real migrations, and Hibernate only validates it.
 */
public abstract class PostgresIT {

    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17");

    static {
        POSTGRES.start(); // ponytail: stopped by Ryuk at JVM exit, not per class, so all ITs share one container
    }
}
