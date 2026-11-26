package com.careflow.consultation;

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
@ContextConfiguration(classes = ConsultationControllerSecurityTest.TestSecurityConfig.class)
class ConsultationControllerSecurityTest {

    @Autowired
    private ConsultationController consultationController;

    @Autowired
    private ConsultationService consultationService;

    @Autowired
    private UserRepository userRepository;

    private static final Long CLINIC_1_ID = 1L;
    private static final Long CLINIC_2_ID = 2L;

    @Configuration
    @EnableMethodSecurity
    static class TestSecurityConfig {

        @Bean
        public ConsultationService consultationService() {
            return Mockito.mock(ConsultationService.class);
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
        public ConsultationController consultationController(ConsultationService consultationService) {
            return new ConsultationController(consultationService);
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

        ConsultationResponse mockResponse = new ConsultationResponse();
        mockResponse.setId(50L);
        mockResponse.setClinic(CLINIC_1_ID);

        when(consultationService.getConsultationById(eq(50L), eq(CLINIC_1_ID))).thenReturn(mockResponse);
        when(consultationService.getAllConsultations(eq(CLINIC_1_ID))).thenReturn(Collections.singletonList(mockResponse));
        when(consultationService.createConsultation(eq(CLINIC_1_ID), any())).thenReturn(mockResponse);
        when(consultationService.updateConsultation(eq(50L), eq(CLINIC_1_ID), any())).thenReturn(mockResponse);
    }

    @Nested
    @DisplayName("GET /api/clinics/{clinicId}/consultations/{id} - getConsultationById")
    class GetConsultationByIdTests {

        @Test
        @WithMockUser(username = "doctor1", roles = {"DOCTOR"})
        @DisplayName("User from correct clinic with required role DOCTOR is allowed")
        void correctClinic_withDoctorRole_isAllowed() {
            ResponseEntity<ConsultationResponse> response =
                    consultationController.getConsultationById(CLINIC_1_ID, 50L);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
            assertThat(response.getBody()).isNotNull();
            assertThat(response.getBody().getId()).isEqualTo(50L);
        }

        @Test
        @WithMockUser(username = "receptionist1", roles = {"RECEPTIONIST"})
        @DisplayName("User from correct clinic with required role RECEPTIONIST is allowed")
        void correctClinic_withReceptionistRole_isAllowed() {
            ResponseEntity<ConsultationResponse> response =
                    consultationController.getConsultationById(CLINIC_1_ID, 50L);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
            assertThat(response.getBody()).isNotNull();
            assertThat(response.getBody().getId()).isEqualTo(50L);
        }

        @Test
        @WithMockUser(username = "doctor1", roles = {"DOCTOR"})
        @DisplayName("User from another clinic is denied with AccessDeniedException, even with DOCTOR role")
        void anotherClinic_withDoctorRole_isDenied() {
            assertThatThrownBy(() -> consultationController.getConsultationById(CLINIC_2_ID, 50L))
                    .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        @WithMockUser(username = "nurse1", roles = {"NURSE"})
        @DisplayName("User without required role (NURSE) is denied with AccessDeniedException")
        void correctClinic_withoutRequiredRole_isDenied() {
            assertThatThrownBy(() -> consultationController.getConsultationById(CLINIC_1_ID, 50L))
                    .isInstanceOf(AccessDeniedException.class);
        }
    }

    @Nested
    @DisplayName("GET /api/clinics/{clinicId}/consultations - getAllConsultations")
    class GetAllConsultationsTests {

        @Test
        @WithMockUser(username = "doctor1", roles = {"DOCTOR"})
        @DisplayName("User from correct clinic with required role DOCTOR is allowed")
        void correctClinic_withDoctorRole_isAllowed() {
            ResponseEntity<List<ConsultationResponse>> response =
                    consultationController.getAllConsultatinos(CLINIC_1_ID);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
            assertThat(response.getBody()).hasSize(1);
        }

        @Test
        @WithMockUser(username = "receptionist1", roles = {"RECEPTIONIST"})
        @DisplayName("User from correct clinic with required role RECEPTIONIST is allowed")
        void correctClinic_withReceptionistRole_isAllowed() {
            ResponseEntity<List<ConsultationResponse>> response =
                    consultationController.getAllConsultatinos(CLINIC_1_ID);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
            assertThat(response.getBody()).hasSize(1);
        }

        @Test
        @WithMockUser(username = "doctor1", roles = {"DOCTOR"})
        @DisplayName("User from another clinic is denied with AccessDeniedException, even with DOCTOR role")
        void anotherClinic_withDoctorRole_isDenied() {
            assertThatThrownBy(() -> consultationController.getAllConsultatinos(CLINIC_2_ID))
                    .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        @WithMockUser(username = "nurse1", roles = {"NURSE"})
        @DisplayName("User without required role (NURSE) is denied with AccessDeniedException")
        void correctClinic_withoutRequiredRole_isDenied() {
            assertThatThrownBy(() -> consultationController.getAllConsultatinos(CLINIC_1_ID))
                    .isInstanceOf(AccessDeniedException.class);
        }
    }

    @Nested
    @DisplayName("POST /api/clinics/{clinicId}/consultations - createConsultation")
    class CreateConsultationTests {

        @Test
        @WithMockUser(username = "doctor1", roles = {"DOCTOR"})
        @DisplayName("User from correct clinic with DOCTOR role is allowed")
        void correctClinic_withDoctorRole_isAllowed() {
            ConsultationCreateRequest request = new ConsultationCreateRequest();
            request.setAppointmentId(10L);
            request.setSymptoms("Fever");
            request.setDiagnosis("Flu");
            request.setTreatment("Rest");

            ResponseEntity<ConsultationResponse> response =
                    consultationController.createConsultation(CLINIC_1_ID, request);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
            assertThat(response.getBody()).isNotNull();
        }

        @Test
        @WithMockUser(username = "doctor1", roles = {"DOCTOR"})
        @DisplayName("Doctor targeting another clinic is denied with AccessDeniedException")
        void anotherClinic_withDoctorRole_isDenied() {
            ConsultationCreateRequest request = new ConsultationCreateRequest();
            request.setAppointmentId(10L);

            assertThatThrownBy(() -> consultationController.createConsultation(CLINIC_2_ID, request))
                    .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        @WithMockUser(username = "receptionist1", roles = {"RECEPTIONIST"})
        @DisplayName("Receptionist from correct clinic is denied with AccessDeniedException (requires DOCTOR)")
        void correctClinic_withReceptionistRole_isDenied() {
            ConsultationCreateRequest request = new ConsultationCreateRequest();
            request.setAppointmentId(10L);

            assertThatThrownBy(() -> consultationController.createConsultation(CLINIC_1_ID, request))
                    .isInstanceOf(AccessDeniedException.class);
        }
    }

    @Nested
    @DisplayName("PUT /api/clinics/{clinicId}/consultations/{id} - updateConsultation")
    class UpdateConsultationTests {

        @Test
        @WithMockUser(username = "doctor1", roles = {"DOCTOR"})
        @DisplayName("Doctor from correct clinic is allowed")
        void correctClinic_withDoctorRole_isAllowed() {
            ConsultationUpdateRequest request = new ConsultationUpdateRequest();
            request.setSymptoms("Improved");
            request.setDiagnosis("Flu");
            request.setTreatment("Rest");

            ResponseEntity<ConsultationResponse> response =
                    consultationController.updateConsultation(50L, CLINIC_1_ID, request);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        }

        @Test
        @WithMockUser(username = "doctor1", roles = {"DOCTOR"})
        @DisplayName("Doctor targeting another clinic is denied with AccessDeniedException")
        void anotherClinic_withDoctorRole_isDenied() {
            ConsultationUpdateRequest request = new ConsultationUpdateRequest();

            assertThatThrownBy(() -> consultationController.updateConsultation(50L, CLINIC_2_ID, request))
                    .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        @WithMockUser(username = "receptionist1", roles = {"RECEPTIONIST"})
        @DisplayName("Receptionist is denied with AccessDeniedException (requires DOCTOR)")
        void correctClinic_withReceptionistRole_isDenied() {
            ConsultationUpdateRequest request = new ConsultationUpdateRequest();

            assertThatThrownBy(() -> consultationController.updateConsultation(50L, CLINIC_1_ID, request))
                    .isInstanceOf(AccessDeniedException.class);
        }
    }

    @Nested
    @DisplayName("DELETE /api/clinics/{clinicId}/consultations/{id} - deleteConsultation")
    class DeleteConsultationTests {

        @Test
        @WithMockUser(username = "doctor1", roles = {"DOCTOR"})
        @DisplayName("Doctor from correct clinic is allowed")
        void correctClinic_withDoctorRole_isAllowed() {
            ResponseEntity<Void> response =
                    consultationController.deleteConsultation(CLINIC_1_ID, 50L);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        }

        @Test
        @WithMockUser(username = "doctor1", roles = {"DOCTOR"})
        @DisplayName("Doctor targeting another clinic is denied with AccessDeniedException")
        void anotherClinic_withDoctorRole_isDenied() {
            assertThatThrownBy(() -> consultationController.deleteConsultation(CLINIC_2_ID, 50L))
                    .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        @WithMockUser(username = "receptionist1", roles = {"RECEPTIONIST"})
        @DisplayName("Receptionist is denied with AccessDeniedException (requires DOCTOR)")
        void correctClinic_withReceptionistRole_isDenied() {
            assertThatThrownBy(() -> consultationController.deleteConsultation(CLINIC_1_ID, 50L))
                    .isInstanceOf(AccessDeniedException.class);
        }
    }
}
