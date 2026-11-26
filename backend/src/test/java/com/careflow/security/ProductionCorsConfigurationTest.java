package com.careflow.security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.mock.env.MockEnvironment;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ProductionCorsConfigurationTest {

    private final SecurityConfig securityConfig = new SecurityConfig(null, null, null, new MockEnvironment());

    @Nested
    @DisplayName("Origin Resolution & Validation Logic")
    class OriginResolutionTests {

        @Test
        @DisplayName("Production: Missing or blank origins property throws IllegalStateException")
        void missingOriginsInProductionThrowsException() {
            assertThatThrownBy(() -> securityConfig.resolveAllowedOrigins(null, true))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("Production environment requires explicitly configured trusted CORS origins");

            assertThatThrownBy(() -> securityConfig.resolveAllowedOrigins("", true))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("Production environment requires explicitly configured trusted CORS origins");

            assertThatThrownBy(() -> securityConfig.resolveAllowedOrigins("   ", true))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("Production environment requires explicitly configured trusted CORS origins");
        }

        @Test
        @DisplayName("Production: Entirely malformed or wildcard origins throw IllegalStateException")
        void malformedOriginsInProductionThrowsException() {
            assertThatThrownBy(() -> securityConfig.resolveAllowedOrigins("*, invalid-url, ftp://not-allowed.com", true))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("All provided origin entries were rejected as malformed or insecure wildcards");

            assertThatThrownBy(() -> securityConfig.resolveAllowedOrigins("not-a-valid-origin", true))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("All provided origin entries were rejected as malformed or insecure wildcards");

            assertThatThrownBy(() -> securityConfig.resolveAllowedOrigins("http://bad origin with spaces", true))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("All provided origin entries were rejected as malformed or insecure wildcards");
        }

        @Test
        @DisplayName("Production: Mixed list filters out malformed/wildcard entries and retains valid origins")
        void mixedEntriesFilterMalformedAndRetainValidOrigins() {
            List<String> origins = securityConfig.resolveAllowedOrigins(
                    "https://app.careflow.com, invalid-origin, *, http://invalid host, https://admin.careflow.com:8443",
                    true
            );

            assertThat(origins).containsExactly("https://app.careflow.com", "https://admin.careflow.com:8443");
        }

        @Test
        @DisplayName("Production: Explicitly configured trusted origins are trimmed and accepted")
        void validProductionOriginsAccepted() {
            List<String> origins = securityConfig.resolveAllowedOrigins(
                    "  https://careflow.example.com  ,  https://portal.careflow.example.com  ",
                    true
            );

            assertThat(origins).containsExactly("https://careflow.example.com", "https://portal.careflow.example.com");
        }

        @Test
        @DisplayName("Development: Empty or blank property returns empty list (allowing fallback to dev defaults)")
        void developmentAllowsEmptyListWithoutException() {
            List<String> origins = securityConfig.resolveAllowedOrigins("", false);
            assertThat(origins).isEmpty();
        }

        @Test
        @DisplayName("Development: Localhost origins with whitespace are trimmed and accepted")
        void developmentLocalhostOriginsAccepted() {
            List<String> origins = securityConfig.resolveAllowedOrigins(
                    " http://localhost:3000 , http://127.0.0.1:3000, http://localhost:5173 ",
                    false
            );

            assertThat(origins).containsExactly("http://localhost:3000", "http://127.0.0.1:3000", "http://localhost:5173");
        }
    }

    @Nested
    @DisplayName("Origin URL Syntax Validation")
    class OriginSyntaxValidationTests {

        @Test
        @DisplayName("Valid HTTP and HTTPS origins with ports are accepted")
        void validOriginsAccepted() {
            assertThat(securityConfig.isValidOrigin("http://localhost:3000")).isTrue();
            assertThat(securityConfig.isValidOrigin("https://app.careflow.com")).isTrue();
            assertThat(securityConfig.isValidOrigin("https://careflow.example.org:8443")).isTrue();
            assertThat(securityConfig.isValidOrigin("http://127.0.0.1:5173")).isTrue();
        }

        @Test
        @DisplayName("Insecure wildcards, paths, queries, credentials, and non-http schemes are rejected")
        void invalidOriginsRejected() {
            assertThat(securityConfig.isValidOrigin("*")).isFalse();
            assertThat(securityConfig.isValidOrigin("")).isFalse();
            assertThat(securityConfig.isValidOrigin("   ")).isFalse();
            assertThat(securityConfig.isValidOrigin(null)).isFalse();
            assertThat(securityConfig.isValidOrigin("ftp://careflow.com")).isFalse();
            assertThat(securityConfig.isValidOrigin("javascript:void(0)")).isFalse();
            assertThat(securityConfig.isValidOrigin("app.careflow.com")).isFalse(); // missing scheme
            assertThat(securityConfig.isValidOrigin("https://app.careflow.com/api")).isFalse(); // origin cannot have path
            assertThat(securityConfig.isValidOrigin("https://user:pass@app.careflow.com")).isFalse(); // no credentials
            assertThat(securityConfig.isValidOrigin("https://app.careflow.com?foo=bar")).isFalse(); // no query
            assertThat(securityConfig.isValidOrigin("https://app.careflow.com#section")).isFalse(); // no fragment
        }
    }
}
