package com.careflow.medicalrecord;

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
@ContextConfiguration(classes = MedicalHistoryControllerSecurityTest.TestSecurityConfig.class)
class MedicalHistoryControllerSecurityTest {

    @Autowired
    private MedicalHistoryController medicalHistoryController;

    @Autowired
    private MedicalHistoryService medicalHistoryService;

    @Autowired
    private UserRepository userRepository;

    private static final Long CLINIC_1_ID = 1L;
    private static final Long CLINIC_2_ID = 2L;

    @Configuration
    @EnableMethodSecurity
    static class TestSecurityConfig {

        @Bean
        public MedicalHistoryService medicalHistoryService() {
            return Mockito.mock(MedicalHistoryService.class);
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
        public MedicalHistoryController medicalHistoryController(MedicalHistoryService medicalHistoryService) {
            return new MedicalHistoryController(medicalHistoryService);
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

        MedicalHistoryResponse mockResponse = new MedicalHistoryResponse();
        mockResponse.setId(15L);
        mockResponse.setClinicId(CLINIC_1_ID);

        when(medicalHistoryService.getMedicalHistoryById(eq(CLINIC_1_ID), eq(15L))).thenReturn(mockResponse);
        when(medicalHistoryService.getAllByClinicId(eq(CLINIC_1_ID))).thenReturn(Collections.singletonList(mockResponse));
        when(medicalHistoryService.getAllByPatientId(eq(CLINIC_1_ID), eq(100L))).thenReturn(Collections.singletonList(mockResponse));
        when(medicalHistoryService.createMedicalHistory(eq(CLINIC_1_ID), any())).thenReturn(mockResponse);
        when(medicalHistoryService.updateMedicalHistory(eq(CLINIC_1_ID), eq(15L), any())).thenReturn(mockResponse);
        when(medicalHistoryService.deleteMedicalHistory(eq(15L), eq(CLINIC_1_ID))).thenReturn(mockResponse);
    }

    @Nested
    @DisplayName("Read Medical History Authorization")
    class ReadMedicalHistorySecurityTests {

        @Test
        @WithMockUser(username = "doctor1", roles = {"DOCTOR"})
        @DisplayName("getMedicalHistoryById: Doctor from correct clinic is allowed")
        void getById_ownClinic_doctor_allowed() {
            ResponseEntity<MedicalHistoryResponse> response =
                    medicalHistoryController.getMedicalHistoryById(CLINIC_1_ID, 15L);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        }

        @Test
        @WithMockUser(username = "nurse1", roles = {"NURSE"})
        @DisplayName("getMedicalHistoryById: Nurse from correct clinic is allowed")
        void getById_ownClinic_nurse_allowed() {
            ResponseEntity<MedicalHistoryResponse> response =
                    medicalHistoryController.getMedicalHistoryById(CLINIC_1_ID, 15L);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        }

        @Test
        @WithMockUser(username = "receptionist1", roles = {"RECEPTIONIST"})
        @DisplayName("getMedicalHistoryById: Receptionist from correct clinic is allowed")
        void getById_ownClinic_receptionist_allowed() {
            ResponseEntity<MedicalHistoryResponse> response =
                    medicalHistoryController.getMedicalHistoryById(CLINIC_1_ID, 15L);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        }

        @Test
        @WithMockUser(username = "doctor1", roles = {"DOCTOR"})
        @DisplayName("getMedicalHistoryById: Doctor targeting another clinic is denied")
        void getById_otherClinic_doctor_denied() {
            assertThatThrownBy(() -> medicalHistoryController.getMedicalHistoryById(CLINIC_2_ID, 15L))
                    .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        @WithMockUser(username = "doctor1", roles = {"DOCTOR"})
        @DisplayName("getAllByClinicId: Doctor from correct clinic is allowed")
        void getAllByClinicId_ownClinic_doctor_allowed() {
            ResponseEntity<List<MedicalHistoryResponse>> response =
                    medicalHistoryController.getAllByClinicId(CLINIC_1_ID);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        }

        @Test
        @WithMockUser(username = "doctor1", roles = {"DOCTOR"})
        @DisplayName("getAllByClinicId: Doctor targeting another clinic is denied")
        void getAllByClinicId_otherClinic_doctor_denied() {
            assertThatThrownBy(() -> medicalHistoryController.getAllByClinicId(CLINIC_2_ID))
                    .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        @WithMockUser(username = "nurse1", roles = {"NURSE"})
        @DisplayName("getAllByPatientId: Nurse from correct clinic is allowed")
        void getAllByPatientId_ownClinic_nurse_allowed() {
            ResponseEntity<List<MedicalHistoryResponse>> response =
                    medicalHistoryController.getAllByPatientId(CLINIC_1_ID, 100L);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        }

        @Test
        @WithMockUser(username = "nurse1", roles = {"NURSE"})
        @DisplayName("getAllByPatientId: Nurse targeting another clinic is denied")
        void getAllByPatientId_otherClinic_nurse_denied() {
            assertThatThrownBy(() -> medicalHistoryController.getAllByPatientId(CLINIC_2_ID, 100L))
                    .isInstanceOf(AccessDeniedException.class);
        }
    }

    @Nested
    @DisplayName("Write Medical History Authorization")
    class WriteMedicalHistorySecurityTests {

        @Test
        @WithMockUser(username = "doctor1", roles = {"DOCTOR"})
        @DisplayName("createConsultation: Doctor from correct clinic is allowed")
        void create_ownClinic_doctor_allowed() {
            MedicalHistoryCreateRequest request = new MedicalHistoryCreateRequest();
            ResponseEntity<MedicalHistoryResponse> response =
                    medicalHistoryController.createConsultation(CLINIC_1_ID, request);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        }

        @Test
        @WithMockUser(username = "doctor1", roles = {"DOCTOR"})
        @DisplayName("createConsultation: Doctor targeting another clinic is denied")
        void create_otherClinic_doctor_denied() {
            MedicalHistoryCreateRequest request = new MedicalHistoryCreateRequest();
            assertThatThrownBy(() -> medicalHistoryController.createConsultation(CLINIC_2_ID, request))
                    .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        @WithMockUser(username = "receptionist1", roles = {"RECEPTIONIST"})
        @DisplayName("createConsultation: Receptionist in own clinic is denied (requires DOCTOR)")
        void create_ownClinic_receptionist_denied() {
            MedicalHistoryCreateRequest request = new MedicalHistoryCreateRequest();
            assertThatThrownBy(() -> medicalHistoryController.createConsultation(CLINIC_1_ID, request))
                    .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        @WithMockUser(username = "nurse1", roles = {"NURSE"})
        @DisplayName("createConsultation: Nurse in own clinic is denied (requires DOCTOR)")
        void create_ownClinic_nurse_denied() {
            MedicalHistoryCreateRequest request = new MedicalHistoryCreateRequest();
            assertThatThrownBy(() -> medicalHistoryController.createConsultation(CLINIC_1_ID, request))
                    .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        @WithMockUser(username = "doctor1", roles = {"DOCTOR"})
        @DisplayName("updateConsultation: Doctor from correct clinic is allowed")
        void update_ownClinic_doctor_allowed() {
            MedicalHistoryUpdateRequest request = new MedicalHistoryUpdateRequest();
            ResponseEntity<MedicalHistoryResponse> response =
                    medicalHistoryController.updateConsultation(CLINIC_1_ID, 15L, request);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        }

        @Test
        @WithMockUser(username = "doctor1", roles = {"DOCTOR"})
        @DisplayName("updateConsultation: Doctor targeting another clinic is denied")
        void update_otherClinic_doctor_denied() {
            MedicalHistoryUpdateRequest request = new MedicalHistoryUpdateRequest();
            assertThatThrownBy(() -> medicalHistoryController.updateConsultation(CLINIC_2_ID, 15L, request))
                    .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        @WithMockUser(username = "receptionist1", roles = {"RECEPTIONIST"})
        @DisplayName("updateConsultation: Receptionist in own clinic is denied (requires DOCTOR)")
        void update_ownClinic_receptionist_denied() {
            MedicalHistoryUpdateRequest request = new MedicalHistoryUpdateRequest();
            assertThatThrownBy(() -> medicalHistoryController.updateConsultation(CLINIC_1_ID, 15L, request))
                    .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        @WithMockUser(username = "doctor1", roles = {"DOCTOR"})
        @DisplayName("deleteConsultation: Doctor from correct clinic is allowed")
        void delete_ownClinic_doctor_allowed() {
            ResponseEntity<Void> response =
                    medicalHistoryController.deleteConsultation(15L, CLINIC_1_ID);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        }

        @Test
        @WithMockUser(username = "doctor1", roles = {"DOCTOR"})
        @DisplayName("deleteConsultation: Doctor targeting another clinic is denied")
        void delete_otherClinic_doctor_denied() {
            assertThatThrownBy(() -> medicalHistoryController.deleteConsultation(15L, CLINIC_2_ID))
                    .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        @WithMockUser(username = "nurse1", roles = {"NURSE"})
        @DisplayName("deleteConsultation: Nurse in own clinic is denied (requires DOCTOR)")
        void delete_ownClinic_nurse_denied() {
            assertThatThrownBy(() -> medicalHistoryController.deleteConsultation(15L, CLINIC_1_ID))
                    .isInstanceOf(AccessDeniedException.class);
        }
    }
}
