package com.careflow;

import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;

/**
 * Shared reusable base class for Spring Boot integration tests requiring a real PostgreSQL database.
 * Uses a singleton PostgreSQL 17 Testcontainer to ensure tests never connect to local development
 * databases or credentials, while sharing container startup across the test suite.
 */
public abstract class AbstractPostgreSqlIntegrationTest {

    private static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine")
            .withDatabaseName("careflow_test")
            .withUsername("test_user")
            .withPassword("test_pass");

    static {
        postgres.start();
    }

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("jwt.secret", () -> "lsd7SSLvuTTaQZlza328CKR2lIJ7D5C/ALY45i36z/Y=");
    }
}
