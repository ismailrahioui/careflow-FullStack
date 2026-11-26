package com.careflow.prescription;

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

import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(SpringExtension.class)
@ContextConfiguration(classes = PrescriptionControllerSecurityTest.TestSecurityConfig.class)
class PrescriptionControllerSecurityTest {

    @Autowired
    private PrescriptionController prescriptionController;

    @Autowired
    private PrescriptionService prescriptionService;

    @Autowired
    private UserRepository userRepository;

    private static final Long CLINIC_1_ID = 1L;
    private static final Long CLINIC_2_ID = 2L;

    @Configuration
    @EnableMethodSecurity
    static class TestSecurityConfig {

        @Bean
        public PrescriptionService prescriptionService() {
            return Mockito.mock(PrescriptionService.class);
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
        public PrescriptionController prescriptionController(PrescriptionService prescriptionService) {
            return new PrescriptionController(prescriptionService);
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

        PrescriptionResponse mockResponse = new PrescriptionResponse();
        mockResponse.setId(20L);
        mockResponse.setClinicId(CLINIC_1_ID);

        PrescriptionItemResponse mockItemResponse = new PrescriptionItemResponse();
        mockItemResponse.setId(30L);
        mockItemResponse.setPrescriptionId(20L);

        when(prescriptionService.createPrescription(eq(CLINIC_1_ID), any())).thenReturn(mockResponse);
        when(prescriptionService.getPrescriptionById(eq(20L), eq(CLINIC_1_ID))).thenReturn(mockResponse);
        when(prescriptionService.getAllPrescriptions(eq(CLINIC_1_ID))).thenReturn(Collections.singletonList(mockResponse));
        when(prescriptionService.updatePrescription(eq(20L), eq(CLINIC_1_ID), any())).thenReturn(mockResponse);
        when(prescriptionService.deletePrescription(eq(20L), eq(CLINIC_1_ID))).thenReturn(mockResponse);

        when(prescriptionService.addPrescriptionItem(eq(20L), eq(CLINIC_1_ID), any())).thenReturn(mockItemResponse);
        when(prescriptionService.getPrescriptionItems(eq(20L), eq(CLINIC_1_ID))).thenReturn(Collections.singletonList(mockItemResponse));
        when(prescriptionService.deletePrescriptionItem(eq(20L), eq(30L), eq(CLINIC_1_ID))).thenReturn(mockItemResponse);
    }

    @Nested
    @DisplayName("Prescription CRUD Authorization")
    class PrescriptionCrudSecurityTests {

        @Test
        @WithMockUser(username = "doctor1", roles = {"DOCTOR"})
        @DisplayName("createPrescription: Doctor from correct clinic is allowed")
        void createPrescription_ownClinic_doctor_allowed() {
            PrescriptionCreateRequest request = new PrescriptionCreateRequest();
            request.setPatientId(1L);
            request.setConsultationId(10L);
            request.setPrescriptionDate(java.time.LocalDateTime.now());

            ResponseEntity<PrescriptionResponse> response =
                    prescriptionController.createPrescription(CLINIC_1_ID, request);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        }

        @Test
        @WithMockUser(username = "doctor1", roles = {"DOCTOR"})
        @DisplayName("createPrescription: Doctor targeting another clinic is denied (Cross-tenant)")
        void createPrescription_otherClinic_doctor_denied() {
            PrescriptionCreateRequest request = new PrescriptionCreateRequest();

            assertThatThrownBy(() -> prescriptionController.createPrescription(CLINIC_2_ID, request))
                    .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        @WithMockUser(username = "receptionist1", roles = {"RECEPTIONIST"})
        @DisplayName("createPrescription: Receptionist in own clinic is denied (requires DOCTOR)")
        void createPrescription_ownClinic_receptionist_denied() {
            PrescriptionCreateRequest request = new PrescriptionCreateRequest();

            assertThatThrownBy(() -> prescriptionController.createPrescription(CLINIC_1_ID, request))
                    .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        @WithMockUser(username = "nurse1", roles = {"NURSE"})
        @DisplayName("getPrescriptionById: Nurse from correct clinic is allowed")
        void getPrescriptionById_ownClinic_nurse_allowed() {
            ResponseEntity<PrescriptionResponse> response =
                    prescriptionController.getPrescriptionById(CLINIC_1_ID, 20L);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        }

        @Test
        @WithMockUser(username = "doctor1", roles = {"DOCTOR"})
        @DisplayName("getPrescriptionById: Doctor targeting another clinic is denied")
        void getPrescriptionById_otherClinic_doctor_denied() {
            assertThatThrownBy(() -> prescriptionController.getPrescriptionById(CLINIC_2_ID, 20L))
                    .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        @WithMockUser(username = "receptionist1", roles = {"RECEPTIONIST"})
        @DisplayName("getAllPrescriptions: Receptionist from correct clinic is allowed")
        void getAllPrescriptions_ownClinic_receptionist_allowed() {
            ResponseEntity<List<PrescriptionResponse>> response =
                    prescriptionController.getAllPrescriptions(CLINIC_1_ID);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        }

        @Test
        @WithMockUser(username = "doctor1", roles = {"DOCTOR"})
        @DisplayName("getAllPrescriptions: Doctor targeting another clinic is denied")
        void getAllPrescriptions_otherClinic_doctor_denied() {
            assertThatThrownBy(() -> prescriptionController.getAllPrescriptions(CLINIC_2_ID))
                    .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        @WithMockUser(username = "doctor1", roles = {"DOCTOR"})
        @DisplayName("updatePrescription: Doctor from correct clinic is allowed")
        void updatePrescription_ownClinic_doctor_allowed() {
            PrescriptionUpdateRequest request = new PrescriptionUpdateRequest();
            ResponseEntity<PrescriptionResponse> response =
                    prescriptionController.updatePrescription(CLINIC_1_ID, 20L, request);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        }

        @Test
        @WithMockUser(username = "doctor1", roles = {"DOCTOR"})
        @DisplayName("updatePrescription: Doctor targeting another clinic is denied")
        void updatePrescription_otherClinic_doctor_denied() {
            PrescriptionUpdateRequest request = new PrescriptionUpdateRequest();
            assertThatThrownBy(() -> prescriptionController.updatePrescription(CLINIC_2_ID, 20L, request))
                    .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        @WithMockUser(username = "nurse1", roles = {"NURSE"})
        @DisplayName("updatePrescription: Nurse in own clinic is denied (requires DOCTOR)")
        void updatePrescription_ownClinic_nurse_denied() {
            PrescriptionUpdateRequest request = new PrescriptionUpdateRequest();
            assertThatThrownBy(() -> prescriptionController.updatePrescription(CLINIC_1_ID, 20L, request))
                    .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        @WithMockUser(username = "doctor1", roles = {"DOCTOR"})
        @DisplayName("deletePrescription: Doctor from correct clinic is allowed")
        void deletePrescription_ownClinic_doctor_allowed() {
            ResponseEntity<PrescriptionResponse> response =
                    prescriptionController.deletePrescription(CLINIC_1_ID, 20L);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        }

        @Test
        @WithMockUser(username = "doctor1", roles = {"DOCTOR"})
        @DisplayName("deletePrescription: Doctor targeting another clinic is denied")
        void deletePrescription_otherClinic_doctor_denied() {
            assertThatThrownBy(() -> prescriptionController.deletePrescription(CLINIC_2_ID, 20L))
                    .isInstanceOf(AccessDeniedException.class);
        }
    }

    @Nested
    @DisplayName("Prescription Items Authorization")
    class PrescriptionItemSecurityTests {

        @Test
        @WithMockUser(username = "doctor1", roles = {"DOCTOR"})
        @DisplayName("addPrescriptionItem: Doctor from correct clinic is allowed")
        void addPrescriptionItem_ownClinic_doctor_allowed() {
            PrescriptionItemRequest request = new PrescriptionItemRequest();
            ResponseEntity<PrescriptionItemResponse> response =
                    prescriptionController.addPrescriptionItem(CLINIC_1_ID, 20L, request);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        }

        @Test
        @WithMockUser(username = "doctor1", roles = {"DOCTOR"})
        @DisplayName("addPrescriptionItem: Doctor targeting another clinic is denied")
        void addPrescriptionItem_otherClinic_doctor_denied() {
            PrescriptionItemRequest request = new PrescriptionItemRequest();
            assertThatThrownBy(() -> prescriptionController.addPrescriptionItem(CLINIC_2_ID, 20L, request))
                    .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        @WithMockUser(username = "receptionist1", roles = {"RECEPTIONIST"})
        @DisplayName("addPrescriptionItem: Receptionist in own clinic is denied (requires DOCTOR)")
        void addPrescriptionItem_ownClinic_receptionist_denied() {
            PrescriptionItemRequest request = new PrescriptionItemRequest();
            assertThatThrownBy(() -> prescriptionController.addPrescriptionItem(CLINIC_1_ID, 20L, request))
                    .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        @WithMockUser(username = "nurse1", roles = {"NURSE"})
        @DisplayName("getPrescriptionItems: Nurse from correct clinic is allowed")
        void getPrescriptionItems_ownClinic_nurse_allowed() {
            ResponseEntity<List<PrescriptionItemResponse>> response =
                    prescriptionController.getPrescriptionItems(CLINIC_1_ID, 20L);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        }

        @Test
        @WithMockUser(username = "nurse1", roles = {"NURSE"})
        @DisplayName("getPrescriptionItems: Nurse targeting another clinic is denied")
        void getPrescriptionItems_otherClinic_nurse_denied() {
            assertThatThrownBy(() -> prescriptionController.getPrescriptionItems(CLINIC_2_ID, 20L))
                    .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        @WithMockUser(username = "doctor1", roles = {"DOCTOR"})
        @DisplayName("deletePrescriptionItem: Doctor from correct clinic is allowed")
        void deletePrescriptionItem_ownClinic_doctor_allowed() {
            ResponseEntity<PrescriptionItemResponse> response =
                    prescriptionController.deletePrescriptionItem(CLINIC_1_ID, 20L, 30L);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        }

        @Test
        @WithMockUser(username = "doctor1", roles = {"DOCTOR"})
        @DisplayName("deletePrescriptionItem: Doctor targeting another clinic is denied")
        void deletePrescriptionItem_otherClinic_doctor_denied() {
            assertThatThrownBy(() -> prescriptionController.deletePrescriptionItem(CLINIC_2_ID, 20L, 30L))
                    .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        @WithMockUser(username = "receptionist1", roles = {"RECEPTIONIST"})
        @DisplayName("deletePrescriptionItem: Receptionist in own clinic is denied (requires DOCTOR)")
        void deletePrescriptionItem_ownClinic_receptionist_denied() {
            assertThatThrownBy(() -> prescriptionController.deletePrescriptionItem(CLINIC_1_ID, 20L, 30L))
                    .isInstanceOf(AccessDeniedException.class);
        }
    }
}
