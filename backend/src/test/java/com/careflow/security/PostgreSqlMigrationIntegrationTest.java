package com.careflow.security;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Assumptions;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.SQLException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Testcontainers(disabledWithoutDocker = true)
class PostgreSqlMigrationIntegrationTest {

    @Container
    private static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine")
            .withDatabaseName("careflow_test")
            .withUsername("test_user")
            .withPassword("test_pass");

    private static Connection connection;
    private static Long testClinicId;

    @BeforeAll
    static void setUp() throws Exception {
        boolean dockerAvailable = false;
        try {
            dockerAvailable = DockerClientFactory.instance().isDockerAvailable();
        } catch (Throwable t) {
            dockerAvailable = false;
        }

        Assumptions.assumeTrue(dockerAvailable, "Docker is not available/running on host. Real PostgreSQL container test skipped.");

        if (!postgres.isRunning()) {
            postgres.start();
        }

        Flyway flyway = Flyway.configure()
                .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .locations("classpath:db/migration")
                .cleanDisabled(false)
                .load();

        flyway.migrate();

        connection = DriverManager.getConnection(
                postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());

        // Insert a clinic for tenant test cases
        try (PreparedStatement stmt = connection.prepareStatement(
                "INSERT INTO clinics (name, clinic_type, address, phone, registration_number) " +
                        "VALUES ('Integration Test Clinic', 'GENERAL_PRACTICE', '123 Test St', '0600000000', 'REG-TEST-001') " +
                        "RETURNING id")) {
            var rs = stmt.executeQuery();
            assertThat(rs.next()).isTrue();
            testClinicId = rs.getLong(1);
        }
    }

    @AfterAll
    static void tearDown() throws Exception {
        if (connection != null && !connection.isClosed()) {
            connection.close();
        }
        if (postgres != null && postgres.isRunning()) {
            postgres.stop();
        }
    }

    private void insertUser(String username, String role, Long clinicId) throws SQLException {
        String sql = "INSERT INTO users (username, password_hash, fullname, role, clinic_id, active) " +
                "VALUES (?, 'hashed_pw', 'Test User', ?, ?, true)";
        try (PreparedStatement stmt = connection.prepareStatement(sql)) {
            stmt.setString(1, username);
            stmt.setString(2, role);
            if (clinicId == null) {
                stmt.setNull(3, java.sql.Types.BIGINT);
            } else {
                stmt.setLong(3, clinicId);
            }
            stmt.executeUpdate();
        }
    }

    @Test
    @DisplayName("Verify that a PLATFORM_ADMIN with clinic_id = NULL is accepted")
    void platformAdminWithNullClinic_isAccepted() throws Exception {
        insertUser("admin_null_clinic", "PLATFORM_ADMIN", null);

        try (PreparedStatement stmt = connection.prepareStatement(
                "SELECT role, clinic_id FROM users WHERE username = 'admin_null_clinic'")) {
            var rs = stmt.executeQuery();
            assertThat(rs.next()).isTrue();
            assertThat(rs.getString("role")).isEqualTo("PLATFORM_ADMIN");
            assertThat(rs.getObject("clinic_id")).isNull();
        }
    }

    @Test
    @DisplayName("Verify that a PLATFORM_ADMIN with a non-null clinic_id is rejected by users_clinic_check")
    void platformAdminWithClinicId_isRejected() {
        assertThatThrownBy(() -> insertUser("admin_with_clinic", "PLATFORM_ADMIN", testClinicId))
                .isInstanceOf(SQLException.class)
                .hasMessageContaining("users_clinic_check");
    }

    @Test
    @DisplayName("Verify that a DOCTOR with a null clinic_id is rejected by users_clinic_check")
    void doctorWithNullClinic_isRejected() {
        assertThatThrownBy(() -> insertUser("doctor_null_clinic", "DOCTOR", null))
                .isInstanceOf(SQLException.class)
                .hasMessageContaining("users_clinic_check");
    }

    @Test
    @DisplayName("Verify that a NURSE with a null clinic_id is rejected by users_clinic_check")
    void nurseWithNullClinic_isRejected() {
        assertThatThrownBy(() -> insertUser("nurse_null_clinic", "NURSE", null))
                .isInstanceOf(SQLException.class)
                .hasMessageContaining("users_clinic_check");
    }

    @Test
    @DisplayName("Verify that a RECEPTIONIST with a null clinic_id is rejected by users_clinic_check")
    void receptionistWithNullClinic_isRejected() {
        assertThatThrownBy(() -> insertUser("receptionist_null_clinic", "RECEPTIONIST", null))
                .isInstanceOf(SQLException.class)
                .hasMessageContaining("users_clinic_check");
    }

    @Test
    @DisplayName("Verify that ordinary clinic users with a valid clinic_id are accepted")
    void ordinaryClinicUsersWithValidClinic_areAccepted() throws Exception {
        insertUser("valid_doctor", "DOCTOR", testClinicId);
        insertUser("valid_nurse", "NURSE", testClinicId);
        insertUser("valid_receptionist", "RECEPTIONIST", testClinicId);

        try (PreparedStatement stmt = connection.prepareStatement(
                "SELECT COUNT(*) FROM users WHERE clinic_id = ? AND role IN ('DOCTOR', 'NURSE', 'RECEPTIONIST')")) {
            stmt.setLong(1, testClinicId);
            var rs = stmt.executeQuery();
            assertThat(rs.next()).isTrue();
            assertThat(rs.getInt(1)).isGreaterThanOrEqualTo(3);
        }
    }

    @Test
    @DisplayName("Verify that existing foreign keys on clinic_id remain enforced")
    void nonExistentClinicForeignKey_isRejected() {
        Long nonExistentClinicId = 9999999L;
        assertThatThrownBy(() -> insertUser("bad_fk_doctor", "DOCTOR", nonExistentClinicId))
                .isInstanceOf(SQLException.class)
                .matches(e -> e.getMessage().toLowerCase().contains("foreign key") || e.getMessage().toLowerCase().contains("violates"));
    }

    @Test
    @DisplayName("Verify that username uniqueness remains enforced")
    void duplicateUsername_isRejected() throws Exception {
        insertUser("unique_user_test", "DOCTOR", testClinicId);

        assertThatThrownBy(() -> insertUser("unique_user_test", "NURSE", testClinicId))
                .isInstanceOf(SQLException.class)
                .matches(e -> e.getMessage().toLowerCase().contains("unique") || e.getMessage().toLowerCase().contains("duplicate"));
    }
}
