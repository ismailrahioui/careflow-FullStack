package com.careflow.user;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.junit.jupiter.SpringExtension;

import com.careflow.clinic.Clinic;
import com.careflow.security.TenantSecurityService;

import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(SpringExtension.class)
@ContextConfiguration(classes = UserControllerSecurityTest.TestSecurityConfig.class)
class UserControllerSecurityTest {

    @Autowired
    private UserController userController;

    @Autowired
    private UserService userService;

    @Autowired
    private UserRepository userRepository;

    private static final Long CLINIC_1_ID = 1L;
    private static final Long CLINIC_2_ID = 2L;

    @Configuration
    @EnableMethodSecurity
    static class TestSecurityConfig {

        @Bean
        public UserService userService() {
            return Mockito.mock(UserService.class);
        }

        @Bean
        public UserRepository userRepository() {
            return Mockito.mock(UserRepository.class);
        }

        @Bean("tenantSecurity")
        public TenantSecurityService tenantSecurityService(UserRepository userRepository) {
            return new TenantSecurityService(userRepository);
        }

        @Bean
        public UserController userController(UserService userService) {
            return new UserController(userService);
        }
    }

    @BeforeEach
    void setUp() {
        Clinic clinic1 = new Clinic();
        clinic1.setId(CLINIC_1_ID);

        User doctorClinic1 = new User();
        doctorClinic1.setId(101L);
        doctorClinic1.setUsername("doctor1");
        doctorClinic1.setRole(Roles.DOCTOR);
        doctorClinic1.setClinic(clinic1);

        User receptionistClinic1 = new User();
        receptionistClinic1.setId(102L);
        receptionistClinic1.setUsername("receptionist1");
        receptionistClinic1.setRole(Roles.RECEPTIONIST);
        receptionistClinic1.setClinic(clinic1);

        User nurseClinic1 = new User();
        nurseClinic1.setId(103L);
        nurseClinic1.setUsername("nurse1");
        nurseClinic1.setRole(Roles.NURSE);
        nurseClinic1.setClinic(clinic1);

        when(userRepository.findByUsername("doctor1")).thenReturn(Optional.of(doctorClinic1));
        when(userRepository.findByUsername("receptionist1")).thenReturn(Optional.of(receptionistClinic1));
        when(userRepository.findByUsername("nurse1")).thenReturn(Optional.of(nurseClinic1));

        UserResponse mockResponse = new UserResponse();
        mockResponse.setId(201L);
        mockResponse.setClinicId(CLINIC_1_ID);
        mockResponse.setFullname("Target User");
        mockResponse.setUsername("targetuser");
        mockResponse.setRole(Roles.RECEPTIONIST);

        when(userService.getUserById(eq(201L), eq(CLINIC_1_ID))).thenReturn(mockResponse);
        when(userService.getAllUsers(eq(CLINIC_1_ID))).thenReturn(Collections.singletonList(mockResponse));
        when(userService.createUser(eq(CLINIC_1_ID), any())).thenReturn(mockResponse);
        when(userService.updateUser(eq(201L), eq(CLINIC_1_ID), any())).thenReturn(mockResponse);
    }

    @Nested
    @DisplayName("GET /api/clinics/{clinicId}/users/{id} - getUserById")
    class GetUserByIdTests {

        @Test
        @WithMockUser(username = "doctor1", roles = {"DOCTOR"})
        @DisplayName("User from correct clinic with DOCTOR role is allowed")
        void correctClinic_withDoctorRole_isAllowed() {
            ResponseEntity<UserResponse> response = userController.getUserById(CLINIC_1_ID, 201L);
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
            assertThat(response.getBody()).isNotNull();
            assertThat(response.getBody().getId()).isEqualTo(201L);
        }

        @Test
        @WithMockUser(username = "receptionist1", roles = {"RECEPTIONIST"})
        @DisplayName("User from correct clinic with RECEPTIONIST role is allowed")
        void correctClinic_withReceptionistRole_isAllowed() {
            ResponseEntity<UserResponse> response = userController.getUserById(CLINIC_1_ID, 201L);
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
            assertThat(response.getBody()).isNotNull();
        }

        @Test
        @WithMockUser(username = "doctor1", roles = {"DOCTOR"})
        @DisplayName("User accessing another clinic is denied")
        void crossClinic_isDenied() {
            assertThatThrownBy(() -> userController.getUserById(CLINIC_2_ID, 201L))
                    .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        @WithMockUser(username = "nurse1", roles = {"NURSE"})
        @DisplayName("User with NURSE role is denied")
        void nurseRole_isDenied() {
            assertThatThrownBy(() -> userController.getUserById(CLINIC_1_ID, 201L))
                    .isInstanceOf(AccessDeniedException.class);
        }
    }

    @Nested
    @DisplayName("GET /api/clinics/{clinicId}/users - getAllUsers")
    class GetAllUsersTests {

        @Test
        @WithMockUser(username = "doctor1", roles = {"DOCTOR"})
        @DisplayName("User from correct clinic with DOCTOR role is allowed")
        void correctClinic_withDoctorRole_isAllowed() {
            ResponseEntity<List<UserResponse>> response = userController.getAllUsers(CLINIC_1_ID);
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
            assertThat(response.getBody()).isNotEmpty();
        }

        @Test
        @WithMockUser(username = "doctor1", roles = {"DOCTOR"})
        @DisplayName("User accessing another clinic is denied")
        void crossClinic_isDenied() {
            assertThatThrownBy(() -> userController.getAllUsers(CLINIC_2_ID))
                    .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        @WithMockUser(username = "nurse1", roles = {"NURSE"})
        @DisplayName("User with NURSE role is denied")
        void nurseRole_isDenied() {
            assertThatThrownBy(() -> userController.getAllUsers(CLINIC_1_ID))
                    .isInstanceOf(AccessDeniedException.class);
        }
    }

    @Nested
    @DisplayName("POST /api/clinics/{clinicId}/users - createUser")
    class CreateUserTests {

        @Test
        @WithMockUser(username = "doctor1", roles = {"DOCTOR"})
        @DisplayName("Doctor creating Doctor account is allowed")
        void doctorCreatingDoctor_isAllowed() {
            UserCreateRequest request = new UserCreateRequest();
            request.setClinicId(CLINIC_1_ID);
            request.setFullname("New Doctor");
            request.setUsername("newdoctor");
            request.setPassword("Secret123!");
            request.setRole(Roles.DOCTOR);

            ResponseEntity<UserResponse> response = userController.createUser(CLINIC_1_ID, request);
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        }

        @Test
        @WithMockUser(username = "doctor1", roles = {"DOCTOR"})
        @DisplayName("Doctor creating Receptionist account is allowed")
        void doctorCreatingReceptionist_isAllowed() {
            UserCreateRequest request = new UserCreateRequest();
            request.setClinicId(CLINIC_1_ID);
            request.setFullname("New Receptionist");
            request.setUsername("newreceptionist");
            request.setPassword("Secret123!");
            request.setRole(Roles.RECEPTIONIST);

            ResponseEntity<UserResponse> response = userController.createUser(CLINIC_1_ID, request);
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        }

        @Test
        @WithMockUser(username = "receptionist1", roles = {"RECEPTIONIST"})
        @DisplayName("Receptionist creating Nurse account is allowed")
        void receptionistCreatingNurse_isAllowed() {
            UserCreateRequest request = new UserCreateRequest();
            request.setClinicId(CLINIC_1_ID);
            request.setFullname("New Nurse");
            request.setUsername("newnurse");
            request.setPassword("Secret123!");
            request.setRole(Roles.NURSE);

            ResponseEntity<UserResponse> response = userController.createUser(CLINIC_1_ID, request);
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        }

        @Test
        @WithMockUser(username = "receptionist1", roles = {"RECEPTIONIST"})
        @DisplayName("Receptionist attempting to create Doctor account is denied at controller level")
        void receptionistCreatingDoctor_isDenied() {
            UserCreateRequest request = new UserCreateRequest();
            request.setClinicId(CLINIC_1_ID);
            request.setFullname("Rogue Doctor");
            request.setUsername("roguedoctor");
            request.setPassword("Secret123!");
            request.setRole(Roles.DOCTOR);

            assertThatThrownBy(() -> userController.createUser(CLINIC_1_ID, request))
                    .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        @WithMockUser(username = "doctor1", roles = {"DOCTOR"})
        @DisplayName("Cross-clinic user creation is denied")
        void crossClinic_isDenied() {
            UserCreateRequest request = new UserCreateRequest();
            request.setClinicId(CLINIC_2_ID);
            request.setFullname("Cross Doctor");
            request.setUsername("crossdoctor");
            request.setPassword("Secret123!");
            request.setRole(Roles.DOCTOR);

            assertThatThrownBy(() -> userController.createUser(CLINIC_2_ID, request))
                    .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        @WithMockUser(username = "nurse1", roles = {"NURSE"})
        @DisplayName("User with NURSE role is denied from creating users")
        void nurseRole_isDenied() {
            UserCreateRequest request = new UserCreateRequest();
            request.setClinicId(CLINIC_1_ID);
            request.setFullname("Nurse Created");
            request.setUsername("nursecreated");
            request.setPassword("Secret123!");
            request.setRole(Roles.NURSE);

            assertThatThrownBy(() -> userController.createUser(CLINIC_1_ID, request))
                    .isInstanceOf(AccessDeniedException.class);
        }
    }

    @Nested
    @DisplayName("PUT /api/clinics/{clinicId}/users/{id} - updateUser")
    class UpdateUserTests {

        @Test
        @WithMockUser(username = "doctor1", roles = {"DOCTOR"})
        @DisplayName("Doctor updating user in same clinic is allowed through controller")
        void doctorUpdatingUser_isAllowed() {
            UserUpdateRequest request = new UserUpdateRequest();
            request.setFullname("Updated User");
            request.setUsername("updateduser");
            request.setPassword("NewSecret123!");

            ResponseEntity<UserResponse> response = userController.updateUser(201L, CLINIC_1_ID, request);
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        }

        @Test
        @WithMockUser(username = "receptionist1", roles = {"RECEPTIONIST"})
        @DisplayName("Receptionist updating user in same clinic is allowed through controller (service verifies self vs other)")
        void receptionistUpdatingUser_isAllowedAtController() {
            UserUpdateRequest request = new UserUpdateRequest();
            request.setFullname("Updated User");
            request.setUsername("updateduser");
            request.setPassword("NewSecret123!");

            ResponseEntity<UserResponse> response = userController.updateUser(201L, CLINIC_1_ID, request);
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        }

        @Test
        @WithMockUser(username = "doctor1", roles = {"DOCTOR"})
        @DisplayName("Cross-clinic update is denied")
        void crossClinic_isDenied() {
            UserUpdateRequest request = new UserUpdateRequest();
            request.setFullname("Updated User");
            request.setUsername("updateduser");
            request.setPassword("NewSecret123!");

            assertThatThrownBy(() -> userController.updateUser(201L, CLINIC_2_ID, request))
                    .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        @WithMockUser(username = "nurse1", roles = {"NURSE"})
        @DisplayName("User with NURSE role is denied")
        void nurseRole_isDenied() {
            UserUpdateRequest request = new UserUpdateRequest();
            request.setFullname("Updated User");
            request.setUsername("updateduser");
            request.setPassword("NewSecret123!");

            assertThatThrownBy(() -> userController.updateUser(201L, CLINIC_1_ID, request))
                    .isInstanceOf(AccessDeniedException.class);
        }
    }

    @Nested
    @DisplayName("DELETE /api/clinics/{clinicId}/users/{id} - deleteUser")
    class DeleteUserTests {

        @Test
        @WithMockUser(username = "doctor1", roles = {"DOCTOR"})
        @DisplayName("Doctor deleting user in same clinic is allowed through controller")
        void doctorDeletingUser_isAllowedAtController() {
            ResponseEntity<Void> response = userController.deleteUser(CLINIC_1_ID, 201L);
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        }

        @Test
        @WithMockUser(username = "doctor1", roles = {"DOCTOR"})
        @DisplayName("Cross-clinic delete is denied")
        void crossClinic_isDenied() {
            assertThatThrownBy(() -> userController.deleteUser(CLINIC_2_ID, 201L))
                    .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        @WithMockUser(username = "nurse1", roles = {"NURSE"})
        @DisplayName("User with NURSE role is denied")
        void nurseRole_isDenied() {
            assertThatThrownBy(() -> userController.deleteUser(CLINIC_1_ID, 201L))
                    .isInstanceOf(AccessDeniedException.class);
        }
    }
}
