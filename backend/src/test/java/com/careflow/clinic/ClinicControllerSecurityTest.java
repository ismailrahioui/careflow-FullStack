package com.careflow.clinic;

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

import com.careflow.security.TenantSecurityService;
import com.careflow.user.Roles;
import com.careflow.user.User;
import com.careflow.user.UserRepository;

import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(SpringExtension.class)
@ContextConfiguration(classes = ClinicControllerSecurityTest.TestSecurityConfig.class)
class ClinicControllerSecurityTest {

    @Autowired
    private ClinicController clinicController;

    @Autowired
    private ClinicService clinicService;

    @Autowired
    private UserRepository userRepository;

    private static final Long CLINIC_1_ID = 1L;
    private static final Long CLINIC_2_ID = 2L;

    @Configuration
    @EnableMethodSecurity
    static class TestSecurityConfig {

        @Bean
        public ClinicService clinicService() {
            return Mockito.mock(ClinicService.class);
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
        public ClinicController clinicController(ClinicService clinicService) {
            return new ClinicController(clinicService);
        }
    }

    @BeforeEach
    void setUp() {
        Clinic clinic1 = new Clinic();
        clinic1.setId(CLINIC_1_ID);

        Clinic clinic2 = new Clinic();
        clinic2.setId(CLINIC_2_ID);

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

        User doctorClinic2 = new User();
        doctorClinic2.setId(201L);
        doctorClinic2.setUsername("doctor2");
        doctorClinic2.setRole(Roles.DOCTOR);
        doctorClinic2.setClinic(clinic2);

        when(userRepository.findByUsername("doctor1")).thenReturn(Optional.of(doctorClinic1));
        when(userRepository.findByUsername("receptionist1")).thenReturn(Optional.of(receptionistClinic1));
        when(userRepository.findByUsername("nurse1")).thenReturn(Optional.of(nurseClinic1));
        when(userRepository.findByUsername("doctor2")).thenReturn(Optional.of(doctorClinic2));

        ClinicResponse mockResponse = new ClinicResponse();
        mockResponse.setId(CLINIC_1_ID);
        mockResponse.setName("Test Clinic");

        when(clinicService.getClinicById(CLINIC_1_ID)).thenReturn(mockResponse);
        when(clinicService.getAllClinics()).thenReturn(Collections.singletonList(mockResponse));
        when(clinicService.createClinic(any())).thenReturn(mockResponse);
        when(clinicService.updateClinic(eq(CLINIC_1_ID), any())).thenReturn(mockResponse);
    }

    @Nested
    @DisplayName("POST /api/clinics - createClinic")
    class CreateClinicTests {

        @Test
        @WithMockUser(username = "doctor1", roles = {"DOCTOR"})
        @DisplayName("Authenticated DOCTOR is allowed to create clinic")
        void doctor_isAllowed() {
            ClinicCreateRequest request = new ClinicCreateRequest();
            request.setName("New Clinic");
            request.setClinicType(ClinicType.GENERAL_PRACTICE);
            request.setAddress("123 Street");
            request.setPhone("0600000000");
            request.setRegistrationNumber("REG-123");

            ResponseEntity<ClinicResponse> response = clinicController.createClinic(request);
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
            assertThat(response.getBody()).isNotNull();
        }

        @Test
        @WithMockUser(username = "nurse1", roles = {"NURSE"})
        @DisplayName("NURSE is denied from creating clinic")
        void nurse_isDenied() {
            ClinicCreateRequest request = new ClinicCreateRequest();
            request.setName("New Clinic");
            request.setClinicType(ClinicType.GENERAL_PRACTICE);
            request.setAddress("123 Street");
            request.setPhone("0600000000");
            request.setRegistrationNumber("REG-123");

            assertThatThrownBy(() -> clinicController.createClinic(request))
                    .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        @WithMockUser(username = "receptionist1", roles = {"RECEPTIONIST"})
        @DisplayName("RECEPTIONIST is denied from creating clinic")
        void receptionist_isDenied() {
            ClinicCreateRequest request = new ClinicCreateRequest();
            request.setName("New Clinic");
            request.setClinicType(ClinicType.GENERAL_PRACTICE);
            request.setAddress("123 Street");
            request.setPhone("0600000000");
            request.setRegistrationNumber("REG-123");

            assertThatThrownBy(() -> clinicController.createClinic(request))
                    .isInstanceOf(AccessDeniedException.class);
        }
    }

    @Nested
    @DisplayName("GET /api/clinics - getAllClinics")
    class GetAllClinicsTests {

        @Test
        @WithMockUser(username = "admin", roles = {"PLATFORM_ADMIN"})
        @DisplayName("Authenticated PLATFORM_ADMIN is allowed to list all clinics")
        void platformAdmin_isAllowed() {
            ResponseEntity<List<ClinicResponse>> response = clinicController.getAllClinics();
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
            assertThat(response.getBody()).isNotEmpty();
        }

        @Test
        @WithMockUser(username = "doctor1", roles = {"DOCTOR"})
        @DisplayName("DOCTOR is denied from listing all clinics")
        void doctor_isDenied() {
            assertThatThrownBy(() -> clinicController.getAllClinics())
                    .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        @WithMockUser(username = "nurse1", roles = {"NURSE"})
        @DisplayName("NURSE is denied from listing all clinics")
        void nurse_isDenied() {
            assertThatThrownBy(() -> clinicController.getAllClinics())
                    .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        @WithMockUser(username = "receptionist1", roles = {"RECEPTIONIST"})
        @DisplayName("RECEPTIONIST is denied from listing all clinics")
        void receptionist_isDenied() {
            assertThatThrownBy(() -> clinicController.getAllClinics())
                    .isInstanceOf(AccessDeniedException.class);
        }
    }

    @Nested
    @DisplayName("GET /api/clinics/{id} - getClinicById")
    class GetClinicByIdTests {

        @Test
        @WithMockUser(username = "doctor1", roles = {"DOCTOR"})
        @DisplayName("DOCTOR from target clinic is allowed")
        void sameClinicDoctor_isAllowed() {
            ResponseEntity<ClinicResponse> response = clinicController.getClinicById(CLINIC_1_ID);
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
            assertThat(response.getBody()).isNotNull();
        }

        @Test
        @WithMockUser(username = "nurse1", roles = {"NURSE"})
        @DisplayName("NURSE from target clinic is allowed")
        void sameClinicNurse_isAllowed() {
            ResponseEntity<ClinicResponse> response = clinicController.getClinicById(CLINIC_1_ID);
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        }

        @Test
        @WithMockUser(username = "receptionist1", roles = {"RECEPTIONIST"})
        @DisplayName("RECEPTIONIST from target clinic is allowed")
        void sameClinicReceptionist_isAllowed() {
            ResponseEntity<ClinicResponse> response = clinicController.getClinicById(CLINIC_1_ID);
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        }

        @Test
        @WithMockUser(username = "doctor2", roles = {"DOCTOR"})
        @DisplayName("DOCTOR from different clinic is denied cross-clinic access")
        void crossClinicDoctor_isDenied() {
            assertThatThrownBy(() -> clinicController.getClinicById(CLINIC_1_ID))
                    .isInstanceOf(AccessDeniedException.class);
        }
    }

    @Nested
    @DisplayName("PUT /api/clinics/{id} - updateClinic")
    class UpdateClinicTests {

        @Test
        @WithMockUser(username = "doctor1", roles = {"DOCTOR"})
        @DisplayName("DOCTOR from target clinic is allowed to update clinic")
        void sameClinicDoctor_isAllowed() {
            ClinicUpdateRequest request = new ClinicUpdateRequest();
            request.setName("Updated Clinic");
            request.setClinicType(ClinicType.GENERAL_PRACTICE);
            request.setAddress("456 Street");
            request.setPhone("0611111111");
            request.setRegistrationNumber("REG-UPDATED");

            ResponseEntity<ClinicResponse> response = clinicController.updateClinic(CLINIC_1_ID, request);
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        }

        @Test
        @WithMockUser(username = "nurse1", roles = {"NURSE"})
        @DisplayName("NURSE from target clinic is denied from updating clinic")
        void sameClinicNurse_isDenied() {
            ClinicUpdateRequest request = new ClinicUpdateRequest();
            request.setName("Updated Clinic");
            request.setClinicType(ClinicType.GENERAL_PRACTICE);
            request.setAddress("456 Street");
            request.setPhone("0611111111");
            request.setRegistrationNumber("REG-UPDATED");

            assertThatThrownBy(() -> clinicController.updateClinic(CLINIC_1_ID, request))
                    .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        @WithMockUser(username = "receptionist1", roles = {"RECEPTIONIST"})
        @DisplayName("RECEPTIONIST from target clinic is denied from updating clinic")
        void sameClinicReceptionist_isDenied() {
            ClinicUpdateRequest request = new ClinicUpdateRequest();
            request.setName("Updated Clinic");
            request.setClinicType(ClinicType.GENERAL_PRACTICE);
            request.setAddress("456 Street");
            request.setPhone("0611111111");
            request.setRegistrationNumber("REG-UPDATED");

            assertThatThrownBy(() -> clinicController.updateClinic(CLINIC_1_ID, request))
                    .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        @WithMockUser(username = "doctor2", roles = {"DOCTOR"})
        @DisplayName("DOCTOR from another clinic is denied cross-clinic update")
        void crossClinicDoctor_isDenied() {
            ClinicUpdateRequest request = new ClinicUpdateRequest();
            request.setName("Updated Clinic");
            request.setClinicType(ClinicType.GENERAL_PRACTICE);
            request.setAddress("456 Street");
            request.setPhone("0611111111");
            request.setRegistrationNumber("REG-UPDATED");

            assertThatThrownBy(() -> clinicController.updateClinic(CLINIC_1_ID, request))
                    .isInstanceOf(AccessDeniedException.class);
        }
    }

    @Nested
    @DisplayName("DELETE /api/clinics/{id} - deleteClinic")
    class DeleteClinicTests {

        @Test
        @WithMockUser(username = "doctor1", roles = {"DOCTOR"})
        @DisplayName("DOCTOR from target clinic is allowed to delete clinic")
        void sameClinicDoctor_isAllowed() {
            ResponseEntity<Void> response = clinicController.deleteClinic(CLINIC_1_ID);
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        }

        @Test
        @WithMockUser(username = "nurse1", roles = {"NURSE"})
        @DisplayName("NURSE from target clinic is denied from deleting clinic")
        void sameClinicNurse_isDenied() {
            assertThatThrownBy(() -> clinicController.deleteClinic(CLINIC_1_ID))
                    .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        @WithMockUser(username = "receptionist1", roles = {"RECEPTIONIST"})
        @DisplayName("RECEPTIONIST from target clinic is denied from deleting clinic")
        void sameClinicReceptionist_isDenied() {
            assertThatThrownBy(() -> clinicController.deleteClinic(CLINIC_1_ID))
                    .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        @WithMockUser(username = "doctor2", roles = {"DOCTOR"})
        @DisplayName("DOCTOR from another clinic is denied cross-clinic delete")
        void crossClinicDoctor_isDenied() {
            assertThatThrownBy(() -> clinicController.deleteClinic(CLINIC_1_ID))
                    .isInstanceOf(AccessDeniedException.class);
        }
    }
}
