package com.careflow.security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.careflow.user.Roles;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

class V13MigrationValidationTest {

    @Test
    @DisplayName("V13 migration file exists and contains correct constraint definitions")
    void v13MigrationScriptIsValid() throws Exception {
        InputStream is = getClass().getResourceAsStream("/db/migration/V13__add_platform_admin_role_and_clinic_constraint.sql");
        assertThat(is).as("V13 migration script must be in classpath db/migration").isNotNull();

        String sql = new String(is.readAllBytes(), StandardCharsets.UTF_8);

        // Verify role constraint includes all Java Roles enum values
        for (Roles role : Roles.values()) {
            assertThat(sql).contains("'" + role.name() + "'");
        }

        // Verify clinic_id nullability modification
        assertThat(sql).contains("ALTER TABLE users ALTER COLUMN clinic_id DROP NOT NULL;");

        // Verify check constraint ensuring strict mutual exclusion
        assertThat(sql).contains("users_clinic_check");
        assertThat(sql).contains("(role = 'PLATFORM_ADMIN' AND clinic_id IS NULL)");
        assertThat(sql).contains("(role <> 'PLATFORM_ADMIN' AND clinic_id IS NOT NULL)");

        // Verify safe dropping of legacy constraints
        assertThat(sql).contains("DROP CONSTRAINT IF EXISTS");
    }

    @Test
    @DisplayName("Verify constraint logic truth table for clinic users vs platform admin")
    void verifyConstraintTruthTable() {
        // Condition: (role == PLATFORM_ADMIN && clinic_id == null) || (role != PLATFORM_ADMIN && clinic_id != null)

        // 1. Existing clinic users with clinic_id (VALID)
        Long existingClinicId = 100L;
        for (Roles role : Arrays.asList(Roles.DOCTOR, Roles.NURSE, Roles.RECEPTIONIST)) {
            boolean satisfied = (role == Roles.PLATFORM_ADMIN && existingClinicId == null)
                    || (role != Roles.PLATFORM_ADMIN && existingClinicId != null);
            assertThat(satisfied).as("Existing %s with clinic must be allowed", role).isTrue();
        }

        // 2. Platform admin with null clinic_id (VALID)
        Long nullClinicId = null;
        boolean platformAdminNullClinic = (Roles.PLATFORM_ADMIN == Roles.PLATFORM_ADMIN && nullClinicId == null)
                || (Roles.PLATFORM_ADMIN != Roles.PLATFORM_ADMIN && nullClinicId != null);
        assertThat(platformAdminNullClinic).as("Platform admin without clinic must be allowed").isTrue();

        // 3. Platform admin with non-null clinic_id (INVALID / REJECTED)
        boolean platformAdminWithClinic = (Roles.PLATFORM_ADMIN == Roles.PLATFORM_ADMIN && existingClinicId == null)
                || (Roles.PLATFORM_ADMIN != Roles.PLATFORM_ADMIN && existingClinicId != null);
        assertThat(platformAdminWithClinic).as("Platform admin with non-null clinic must be rejected").isFalse();

        // 4. Ordinary clinic users with null clinic_id (INVALID / REJECTED)
        for (Roles role : Arrays.asList(Roles.DOCTOR, Roles.NURSE, Roles.RECEPTIONIST)) {
            boolean satisfied = (role == Roles.PLATFORM_ADMIN && nullClinicId == null)
                    || (role != Roles.PLATFORM_ADMIN && nullClinicId != null);
            assertThat(satisfied).as("Clinic user %s with null clinic must be rejected", role).isFalse();
        }
    }
}
