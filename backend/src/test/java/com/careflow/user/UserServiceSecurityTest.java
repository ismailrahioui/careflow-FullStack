package com.careflow.user;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.careflow.clinic.Clinic;
import com.careflow.clinic.ClinicRepository;

import java.time.Instant;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserServiceSecurityTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private ClinicRepository clinicRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    private UserService userService;

    private static final Long CLINIC_1_ID = 1L;
    private static final Long CLINIC_2_ID = 2L;

    private Clinic clinic1;
    private Clinic clinic2;
    private User doctor1;
    private User doctor2;
    private User receptionist1;
    private User nurse1;
    private User otherClinicDoctor;

    @BeforeEach
    void setUp() {
        userService = new UserService(clinicRepository, userRepository, passwordEncoder);

        clinic1 = new Clinic();
        clinic1.setId(CLINIC_1_ID);

        clinic2 = new Clinic();
        clinic2.setId(CLINIC_2_ID);

        doctor1 = new User();
        doctor1.setId(101L);
        doctor1.setUsername("doctor1");
        doctor1.setFullName("Dr. One");
        doctor1.setRole(Roles.DOCTOR);
        doctor1.setClinic(clinic1);
        doctor1.setActive(true);
        doctor1.setCreatedAt(Instant.now());

        doctor2 = new User();
        doctor2.setId(102L);
        doctor2.setUsername("doctor2");
        doctor2.setFullName("Dr. Two");
        doctor2.setRole(Roles.DOCTOR);
        doctor2.setClinic(clinic1);
        doctor2.setActive(true);
        doctor2.setCreatedAt(Instant.now());

        receptionist1 = new User();
        receptionist1.setId(103L);
        receptionist1.setUsername("receptionist1");
        receptionist1.setFullName("Receptionist One");
        receptionist1.setRole(Roles.RECEPTIONIST);
        receptionist1.setClinic(clinic1);
        receptionist1.setActive(true);
        receptionist1.setCreatedAt(Instant.now());

        nurse1 = new User();
        nurse1.setId(104L);
        nurse1.setUsername("nurse1");
        nurse1.setFullName("Nurse One");
        nurse1.setRole(Roles.NURSE);
        nurse1.setClinic(clinic1);
        nurse1.setActive(true);
        nurse1.setCreatedAt(Instant.now());

        otherClinicDoctor = new User();
        otherClinicDoctor.setId(201L);
        otherClinicDoctor.setUsername("otherDoctor");
        otherClinicDoctor.setFullName("Other Doctor");
        otherClinicDoctor.setRole(Roles.DOCTOR);
        otherClinicDoctor.setClinic(clinic2);
        otherClinicDoctor.setActive(true);
        otherClinicDoctor.setCreatedAt(Instant.now());

        lenient().when(userRepository.findByUsername("doctor1")).thenReturn(Optional.of(doctor1));
        lenient().when(userRepository.findByUsername("doctor2")).thenReturn(Optional.of(doctor2));
        lenient().when(userRepository.findByUsername("receptionist1")).thenReturn(Optional.of(receptionist1));
        lenient().when(userRepository.findByUsername("nurse1")).thenReturn(Optional.of(nurse1));
        lenient().when(userRepository.findByUsername("otherDoctor")).thenReturn(Optional.of(otherClinicDoctor));

        lenient().when(passwordEncoder.encode(any())).thenReturn("hashed_password");
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private void authenticateAs(User user) {
        Authentication auth = new UsernamePasswordAuthenticationToken(
                user.getUsername(),
                "password",
                Collections.singletonList(new SimpleGrantedAuthority("ROLE_" + user.getRole().name()))
        );
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(auth);
        SecurityContextHolder.setContext(context);
    }

    @Nested
    @DisplayName("User Creation Authorization")
    class UserCreationTests {

        @Test
        @DisplayName("Receptionist attempting to create a DOCTOR account is rejected at service layer")
        void receptionistCreatingDoctor_throwsAccessDeniedException() {
            authenticateAs(receptionist1);

            UserCreateRequest request = new UserCreateRequest();
            request.setClinicId(CLINIC_1_ID);
            request.setFullname("New Doctor");
            request.setUsername("newdoctor");
            request.setPassword("Secret123!");
            request.setRole(Roles.DOCTOR);

            assertThatThrownBy(() -> userService.createUser(CLINIC_1_ID, request))
                    .isInstanceOf(AccessDeniedException.class)
                    .hasMessageContaining("Only doctors are permitted to create Doctor accounts");
        }

        @Test
        @DisplayName("Attempting to create a PLATFORM_ADMIN account via clinic user creation is denied")
        void creatingPlatformAdmin_throwsAccessDeniedException() {
            authenticateAs(doctor1);

            UserCreateRequest request = new UserCreateRequest();
            request.setClinicId(CLINIC_1_ID);
            request.setFullname("Rogue Admin");
            request.setUsername("rogueadmin");
            request.setPassword("Secret123!");
            request.setRole(Roles.PLATFORM_ADMIN);

            assertThatThrownBy(() -> userService.createUser(CLINIC_1_ID, request))
                    .isInstanceOf(AccessDeniedException.class)
                    .hasMessageContaining("Platform administrator accounts cannot be created through clinic user management");
        }

        @Test
        @DisplayName("Doctor creating a DOCTOR account is allowed")
        void doctorCreatingDoctor_succeeds() {
            authenticateAs(doctor1);

            UserCreateRequest request = new UserCreateRequest();
            request.setClinicId(CLINIC_1_ID);
            request.setFullname("New Doctor");
            request.setUsername("newdoctor");
            request.setPassword("Secret123!");
            request.setRole(Roles.DOCTOR);

            when(clinicRepository.findById(CLINIC_1_ID)).thenReturn(Optional.of(clinic1));
            when(userRepository.existsByUsername("newdoctor")).thenReturn(false);
            when(userRepository.save(any(User.class))).thenAnswer(invocation -> {
                User u = invocation.getArgument(0);
                u.setId(999L);
                return u;
            });

            UserResponse response = userService.createUser(CLINIC_1_ID, request);
            assertThat(response).isNotNull();
            assertThat(response.getRole()).isEqualTo(Roles.DOCTOR);
            assertThat(response.getUsername()).isEqualTo("newdoctor");
        }

        @Test
        @DisplayName("Receptionist creating a RECEPTIONIST or NURSE account is allowed")
        void receptionistCreatingStaff_succeeds() {
            authenticateAs(receptionist1);

            UserCreateRequest request = new UserCreateRequest();
            request.setClinicId(CLINIC_1_ID);
            request.setFullname("New Nurse");
            request.setUsername("newnurse");
            request.setPassword("Secret123!");
            request.setRole(Roles.NURSE);

            when(clinicRepository.findById(CLINIC_1_ID)).thenReturn(Optional.of(clinic1));
            when(userRepository.existsByUsername("newnurse")).thenReturn(false);
            when(userRepository.save(any(User.class))).thenAnswer(invocation -> {
                User u = invocation.getArgument(0);
                u.setId(999L);
                return u;
            });

            UserResponse response = userService.createUser(CLINIC_1_ID, request);
            assertThat(response).isNotNull();
            assertThat(response.getRole()).isEqualTo(Roles.NURSE);
        }

        @Test
        @DisplayName("Cross-clinic user creation is denied")
        void crossClinicUserCreation_throwsAccessDeniedException() {
            authenticateAs(otherClinicDoctor);

            UserCreateRequest request = new UserCreateRequest();
            request.setClinicId(CLINIC_1_ID);
            request.setFullname("Attacker User");
            request.setUsername("attacker");
            request.setPassword("Secret123!");
            request.setRole(Roles.DOCTOR);

            assertThatThrownBy(() -> userService.createUser(CLINIC_1_ID, request))
                    .isInstanceOf(AccessDeniedException.class)
                    .hasMessageContaining("You do not have access to this clinic");
        }

        @Test
        @DisplayName("Mismatched request body clinicId and path clinicId is denied")
        void mismatchedClinicId_throwsAccessDeniedException() {
            authenticateAs(doctor1);

            UserCreateRequest request = new UserCreateRequest();
            request.setClinicId(CLINIC_2_ID);
            request.setFullname("Tampered Clinic User");
            request.setUsername("tampered");
            request.setPassword("Secret123!");
            request.setRole(Roles.NURSE);

            assertThatThrownBy(() -> userService.createUser(CLINIC_1_ID, request))
                    .isInstanceOf(AccessDeniedException.class)
                    .hasMessageContaining("Request clinic ID does not match path clinic ID");
        }
    }

    @Nested
    @DisplayName("User Update Authorization")
    class UserUpdateTests {

        @Test
        @DisplayName("Receptionist updating own profile and credentials is allowed (Settings.jsx contract)")
        void receptionistSelfUpdate_succeeds() {
            authenticateAs(receptionist1);

            UserUpdateRequest request = new UserUpdateRequest();
            request.setFullname("Updated Receptionist Name");
            request.setUsername("receptionist1");
            request.setPassword("NewSecretPass123!");

            when(userRepository.findByIdAndClinicId(receptionist1.getId(), CLINIC_1_ID))
                    .thenReturn(Optional.of(receptionist1));
            when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

            UserResponse response = userService.updateUser(receptionist1.getId(), CLINIC_1_ID, request);
            assertThat(response).isNotNull();
            assertThat(response.getFullname()).isEqualTo("Updated Receptionist Name");
            verify(passwordEncoder).encode("NewSecretPass123!");
        }

        @Test
        @DisplayName("Receptionist attempting to modify another user's account is rejected")
        void receptionistModifyingOtherUser_throwsAccessDeniedException() {
            authenticateAs(receptionist1);

            UserUpdateRequest request = new UserUpdateRequest();
            request.setFullname("Hacked Name");
            request.setUsername("hacked");
            request.setPassword("HackedPassword123!");

            when(userRepository.findByIdAndClinicId(doctor1.getId(), CLINIC_1_ID))
                    .thenReturn(Optional.of(doctor1));

            assertThatThrownBy(() -> userService.updateUser(doctor1.getId(), CLINIC_1_ID, request))
                    .isInstanceOf(AccessDeniedException.class)
                    .hasMessageContaining("Receptionists are not permitted to modify other users' accounts");
        }

        @Test
        @DisplayName("Doctor updating own account is allowed")
        void doctorSelfUpdate_succeeds() {
            authenticateAs(doctor1);

            UserUpdateRequest request = new UserUpdateRequest();
            request.setFullname("Dr. One Updated");
            request.setUsername("doctor1");
            request.setPassword("NewDoctorPass123!");

            when(userRepository.findByIdAndClinicId(doctor1.getId(), CLINIC_1_ID))
                    .thenReturn(Optional.of(doctor1));
            when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

            UserResponse response = userService.updateUser(doctor1.getId(), CLINIC_1_ID, request);
            assertThat(response).isNotNull();
            assertThat(response.getFullname()).isEqualTo("Dr. One Updated");
        }

        @Test
        @DisplayName("Doctor updating staff (Nurse/Receptionist) credentials/profile is allowed")
        void doctorUpdatingStaff_succeeds() {
            authenticateAs(doctor1);

            UserUpdateRequest request = new UserUpdateRequest();
            request.setFullname("Nurse One Reset");
            request.setUsername("nurse1");
            request.setPassword("ResetPass123!");

            when(userRepository.findByIdAndClinicId(nurse1.getId(), CLINIC_1_ID))
                    .thenReturn(Optional.of(nurse1));
            when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

            UserResponse response = userService.updateUser(nurse1.getId(), CLINIC_1_ID, request);
            assertThat(response).isNotNull();
            assertThat(response.getFullname()).isEqualTo("Nurse One Reset");
        }

        @Test
        @DisplayName("Doctor attempting to modify another Doctor's credentials is rejected")
        void doctorModifyingAnotherDoctor_throwsAccessDeniedException() {
            authenticateAs(doctor1);

            UserUpdateRequest request = new UserUpdateRequest();
            request.setFullname("Dr. Two Takeover");
            request.setUsername("doctor2");
            request.setPassword("HijackPass123!");

            when(userRepository.findByIdAndClinicId(doctor2.getId(), CLINIC_1_ID))
                    .thenReturn(Optional.of(doctor2));

            assertThatThrownBy(() -> userService.updateUser(doctor2.getId(), CLINIC_1_ID, request))
                    .isInstanceOf(AccessDeniedException.class)
                    .hasMessageContaining("Doctors are not permitted to modify another doctor's account credentials");
        }

        @Test
        @DisplayName("Cross-clinic update attempt is rejected")
        void crossClinicUpdate_throwsAccessDeniedException() {
            authenticateAs(otherClinicDoctor);

            UserUpdateRequest request = new UserUpdateRequest();
            request.setFullname("Cross Clinic Update");
            request.setUsername("cross");
            request.setPassword("Pass123!");

            assertThatThrownBy(() -> userService.updateUser(doctor1.getId(), CLINIC_1_ID, request))
                    .isInstanceOf(AccessDeniedException.class)
                    .hasMessageContaining("You do not have access to this clinic");
        }
    }

    @Nested
    @DisplayName("User Deletion Authorization & Safeguards")
    class UserDeletionTests {

        @Test
        @DisplayName("User attempting self-deletion is prevented by safeguard")
        void userSelfDeletion_throwsIllegalStateException() {
            authenticateAs(doctor1);

            when(userRepository.findByIdAndClinicId(doctor1.getId(), CLINIC_1_ID))
                    .thenReturn(Optional.of(doctor1));

            assertThatThrownBy(() -> userService.deleteUser(doctor1.getId(), CLINIC_1_ID))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("Users cannot delete their own account");
        }

        @Test
        @DisplayName("Receptionist attempting to delete a Doctor account is rejected")
        void receptionistDeletingDoctor_throwsAccessDeniedException() {
            authenticateAs(receptionist1);

            when(userRepository.findByIdAndClinicId(doctor1.getId(), CLINIC_1_ID))
                    .thenReturn(Optional.of(doctor1));

            assertThatThrownBy(() -> userService.deleteUser(doctor1.getId(), CLINIC_1_ID))
                    .isInstanceOf(AccessDeniedException.class)
                    .hasMessageContaining("Receptionists are not permitted to delete Doctor accounts");
        }

        @Test
        @DisplayName("Attempting to delete the last remaining doctor in the clinic is prevented")
        void deletingLastDoctorInClinic_throwsIllegalStateException() {
            authenticateAs(doctor1);

            // doctor1 is deleting doctor2, but doctorCount is only 1 doctor total
            when(userRepository.findByIdAndClinicId(doctor2.getId(), CLINIC_1_ID))
                    .thenReturn(Optional.of(doctor2));
            when(userRepository.findAllByClinicId(CLINIC_1_ID))
                    .thenReturn(Collections.singletonList(doctor2));

            assertThatThrownBy(() -> userService.deleteUser(doctor2.getId(), CLINIC_1_ID))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("Cannot delete the only remaining doctor in the clinic");
        }

        @Test
        @DisplayName("Doctor deleting another Doctor when multiple doctors exist is allowed")
        void doctorDeletingAnotherDoctorWithMultipleDoctors_succeeds() {
            authenticateAs(doctor1);

            when(userRepository.findByIdAndClinicId(doctor2.getId(), CLINIC_1_ID))
                    .thenReturn(Optional.of(doctor2));
            when(userRepository.findAllByClinicId(CLINIC_1_ID))
                    .thenReturn(Arrays.asList(doctor1, doctor2));

            UserResponse response = userService.deleteUser(doctor2.getId(), CLINIC_1_ID);
            assertThat(response).isNotNull();
            assertThat(response.getUsername()).isEqualTo("doctor2");
            verify(userRepository).delete(doctor2);
        }

        @Test
        @DisplayName("Doctor deleting staff (Nurse/Receptionist) is allowed")
        void doctorDeletingStaff_succeeds() {
            authenticateAs(doctor1);

            when(userRepository.findByIdAndClinicId(nurse1.getId(), CLINIC_1_ID))
                    .thenReturn(Optional.of(nurse1));

            UserResponse response = userService.deleteUser(nurse1.getId(), CLINIC_1_ID);
            assertThat(response).isNotNull();
            verify(userRepository).delete(nurse1);
        }

        @Test
        @DisplayName("Cross-clinic deletion attempt is rejected")
        void crossClinicDelete_throwsAccessDeniedException() {
            authenticateAs(otherClinicDoctor);

            assertThatThrownBy(() -> userService.deleteUser(doctor1.getId(), CLINIC_1_ID))
                    .isInstanceOf(AccessDeniedException.class)
                    .hasMessageContaining("You do not have access to this clinic");
        }
    }

    @Nested
    @DisplayName("Tenant Isolation for Query Methods")
    class TenantIsolationQueryTests {

        @Test
        @DisplayName("Cross-clinic getUserById is rejected")
        void crossClinicGetUserById_throwsAccessDeniedException() {
            authenticateAs(otherClinicDoctor);

            assertThatThrownBy(() -> userService.getUserById(doctor1.getId(), CLINIC_1_ID))
                    .isInstanceOf(AccessDeniedException.class)
                    .hasMessageContaining("You do not have access to this clinic");
        }

        @Test
        @DisplayName("Cross-clinic getAllUsers is rejected")
        void crossClinicGetAllUsers_throwsAccessDeniedException() {
            authenticateAs(otherClinicDoctor);

            assertThatThrownBy(() -> userService.getAllUsers(CLINIC_1_ID))
                    .isInstanceOf(AccessDeniedException.class)
                    .hasMessageContaining("You do not have access to this clinic");
        }
    }
}
