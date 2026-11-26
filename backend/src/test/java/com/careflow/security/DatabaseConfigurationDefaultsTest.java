package com.careflow.security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class DatabaseConfigurationDefaultsTest {

    @Test
    @DisplayName("application.yml datasource username defaults to 'careflow' aligning with Compose")
    void datasourceUsernameDefaultsToCareFlow() {
        Yaml yaml = new Yaml();
        try (InputStream in = getClass().getClassLoader().getResourceAsStream("application.yml")) {
            Iterable<Object> docs = yaml.loadAll(in);
            Object firstDoc = docs.iterator().next();
            assertThat(firstDoc).isInstanceOf(Map.class);

            @SuppressWarnings("unchecked")
            Map<String, Object> root = (Map<String, Object>) firstDoc;
            @SuppressWarnings("unchecked")
            Map<String, Object> spring = (Map<String, Object>) root.get("spring");
            @SuppressWarnings("unchecked")
            Map<String, Object> datasource = (Map<String, Object>) spring.get("datasource");

            String url = (String) datasource.get("url");
            String username = (String) datasource.get("username");

            assertThat(username).isEqualTo("${DB_USERNAME:careflow}");
            assertThat(url).contains("${DB_HOST:localhost}");
            assertThat(url).contains("${DB_PORT:5432}");
            assertThat(url).contains("${DB_NAME:careflow}");
        } catch (Exception e) {
            throw new RuntimeException("Failed to read application.yml", e);
        }
    }

    @Test
    @DisplayName("compose.yaml default database credentials match backend datasource defaults")
    void composeYamlDefaultsMatchBackendDatasource() throws Exception {
        Path composePath = Path.of("../../compose.yaml");
        if (!Files.exists(composePath)) {
            composePath = Path.of("../compose.yaml");
        }
        if (!Files.exists(composePath)) {
            composePath = Path.of("e:/Java/CareFlow/Backend/compose.yaml");
        }

        assertThat(Files.exists(composePath))
                .as("compose.yaml should exist at %s", composePath.toAbsolutePath())
                .isTrue();

        String composeContent = Files.readString(composePath);

        // Verify DB service user defaults to careflow
        assertThat(composeContent).contains("POSTGRES_USER: ${DB_USERNAME:-careflow}");
        assertThat(composeContent).contains("POSTGRES_DB: careflow");

        // Verify backend DB user defaults to careflow
        assertThat(composeContent).contains("DB_USERNAME: ${DB_USERNAME:-careflow}");
        assertThat(composeContent).contains("DB_NAME: careflow");

        // Verify JWT_EXPIRATION_MS is forwarded with default 86400000
        assertThat(composeContent).contains("JWT_EXPIRATION_MS: ${JWT_EXPIRATION_MS:-86400000}");
    }

    @Test
    @DisplayName("application.yml configures server.port with PORT env fallback, graceful shutdown, and tomcat threads")
    void serverConfigurationDefaultsAreConfigured() {
        Yaml yaml = new Yaml();
        try (InputStream in = getClass().getClassLoader().getResourceAsStream("application.yml")) {
            Iterable<Object> docs = yaml.loadAll(in);
            Object firstDoc = docs.iterator().next();
            assertThat(firstDoc).isInstanceOf(Map.class);

            @SuppressWarnings("unchecked")
            Map<String, Object> root = (Map<String, Object>) firstDoc;
            @SuppressWarnings("unchecked")
            Map<String, Object> server = (Map<String, Object>) root.get("server");

            assertThat(server).isNotNull();
            assertThat(server.get("port")).isEqualTo("${PORT:8080}");
            assertThat(server.get("shutdown")).isEqualTo("graceful");

            @SuppressWarnings("unchecked")
            Map<String, Object> tomcat = (Map<String, Object>) server.get("tomcat");
            assertThat(tomcat).isNotNull();

            @SuppressWarnings("unchecked")
            Map<String, Object> threads = (Map<String, Object>) tomcat.get("threads");
            assertThat(threads).isNotNull();
            assertThat(threads.get("max")).isEqualTo(30);
            assertThat(threads.get("min-spare")).isEqualTo(5);
        } catch (Exception e) {
            throw new RuntimeException("Failed to read application.yml", e);
        }
    }
}

