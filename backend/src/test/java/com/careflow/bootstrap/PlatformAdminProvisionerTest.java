package com.careflow.bootstrap;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import com.careflow.user.Roles;
import com.careflow.user.User;
import com.careflow.user.UserRepository;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PlatformAdminProvisionerTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    private PlatformAdminProvisioner provisioner;

    @BeforeEach
    void setUp() {
        provisioner = new PlatformAdminProvisioner(userRepository, passwordEncoder);
    }

    @Test
    @DisplayName("Provisioning is skipped when username or password environment variables are missing")
    void skippedWhenCredentialsBlank() {
        ReflectionTestUtils.setField(provisioner, "adminUsername", "");
        ReflectionTestUtils.setField(provisioner, "adminPassword", "");

        provisioner.run(new DefaultApplicationArguments());

        verify(userRepository, never()).findByUsername(anyString());
        verify(userRepository, never()).save(any());
    }

    @Test
    @DisplayName("Provisioning creates PLATFORM_ADMIN with encoded password, active status, and null clinic")
    void provisionsPlatformAdminSuccessfully() {
        ReflectionTestUtils.setField(provisioner, "adminUsername", "sysadmin");
        ReflectionTestUtils.setField(provisioner, "adminPassword", "SuperSecret123!");
        ReflectionTestUtils.setField(provisioner, "adminFullName", "Main System Admin");

        when(userRepository.findByUsername("sysadmin")).thenReturn(Optional.empty());
        when(passwordEncoder.encode("SuperSecret123!")).thenReturn("hashed_super_secret");

        provisioner.run(new DefaultApplicationArguments());

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(userCaptor.capture());

        User savedUser = userCaptor.getValue();
        assertThat(savedUser.getUsername()).isEqualTo("sysadmin");
        assertThat(savedUser.getFullName()).isEqualTo("Main System Admin");
        assertThat(savedUser.getPasswordHash()).isEqualTo("hashed_super_secret");
        assertThat(savedUser.getRole()).isEqualTo(Roles.PLATFORM_ADMIN);
        assertThat(savedUser.getClinic()).isNull();
        assertThat(savedUser.isActive()).isTrue();
    }

    @Test
    @DisplayName("Repeated execution skips provisioning and does NOT reset existing credentials when user is PLATFORM_ADMIN")
    void repeatedExecutionSkipsWithoutResettingCredentials() {
        ReflectionTestUtils.setField(provisioner, "adminUsername", "sysadmin");
        ReflectionTestUtils.setField(provisioner, "adminPassword", "DifferentPassword123!");
        ReflectionTestUtils.setField(provisioner, "adminFullName", "Main System Admin");

        User existingAdmin = new User();
        existingAdmin.setUsername("sysadmin");
        existingAdmin.setRole(Roles.PLATFORM_ADMIN);
        existingAdmin.setPasswordHash("original_hashed_secret");

        when(userRepository.findByUsername("sysadmin")).thenReturn(Optional.of(existingAdmin));

        provisioner.run(new DefaultApplicationArguments());

        verify(passwordEncoder, never()).encode(anyString());
        verify(userRepository, never()).save(any());
        assertThat(existingAdmin.getPasswordHash()).isEqualTo("original_hashed_secret");
        assertThat(existingAdmin.getRole()).isEqualTo(Roles.PLATFORM_ADMIN);
    }

    @Test
    @DisplayName("Collision: When configured username belongs to a non-PLATFORM_ADMIN, skips provisioning without modifying account")
    void usernameBelongsToNonAdmin_skipsProvisioningWithoutModifyingAccount() {
        ReflectionTestUtils.setField(provisioner, "adminUsername", "doctor_user");
        ReflectionTestUtils.setField(provisioner, "adminPassword", "NewPassword123!");
        ReflectionTestUtils.setField(provisioner, "adminFullName", "Attempted Overwrite");

        User existingDoctor = new User();
        existingDoctor.setUsername("doctor_user");
        existingDoctor.setRole(Roles.DOCTOR);
        existingDoctor.setPasswordHash("doctor_original_password");

        when(userRepository.findByUsername("doctor_user")).thenReturn(Optional.of(existingDoctor));

        provisioner.run(new DefaultApplicationArguments());

        verify(passwordEncoder, never()).encode(anyString());
        verify(userRepository, never()).save(any());
        assertThat(existingDoctor.getRole()).isEqualTo(Roles.DOCTOR);
        assertThat(existingDoctor.getPasswordHash()).isEqualTo("doctor_original_password");
    }
}
