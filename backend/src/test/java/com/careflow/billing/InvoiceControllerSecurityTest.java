package com.careflow.billing;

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

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(SpringExtension.class)
@ContextConfiguration(classes = InvoiceControllerSecurityTest.TestSecurityConfig.class)
class InvoiceControllerSecurityTest {

    @Autowired
    private InvoiceController invoiceController;

    @Autowired
    private InvoiceService invoiceService;

    @Autowired
    private UserRepository userRepository;

    private static final Long CLINIC_1_ID = 1L;
    private static final Long CLINIC_2_ID = 2L;

    @Configuration
    @EnableMethodSecurity
    static class TestSecurityConfig {

        @Bean
        public InvoiceService invoiceService() {
            return Mockito.mock(InvoiceService.class);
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
        public InvoiceController invoiceController(InvoiceService invoiceService) {
            return new InvoiceController(invoiceService);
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

        InvoiceResponse mockResponse = new InvoiceResponse();
        mockResponse.setId(40L);
        mockResponse.setClinicId(CLINIC_1_ID);
        mockResponse.setTotalAmount(BigDecimal.valueOf(150.00));

        when(invoiceService.getInvoiceById(eq(40L), eq(CLINIC_1_ID))).thenReturn(mockResponse);
        when(invoiceService.getAllInvoices(eq(CLINIC_1_ID))).thenReturn(Collections.singletonList(mockResponse));
        when(invoiceService.createInvoice(eq(CLINIC_1_ID), any())).thenReturn(mockResponse);
        when(invoiceService.updateInvoice(eq(40L), eq(CLINIC_1_ID), any())).thenReturn(mockResponse);
        when(invoiceService.deleteInvoice(eq(40L), eq(CLINIC_1_ID))).thenReturn(mockResponse);
    }

    @Nested
    @DisplayName("Invoice Read Security Tests")
    class ReadInvoiceSecurityTests {

        @Test
        @WithMockUser(username = "doctor1", roles = {"DOCTOR"})
        @DisplayName("getInvoiceById: Doctor from correct clinic is allowed")
        void getInvoiceById_ownClinic_doctor_allowed() {
            ResponseEntity<InvoiceResponse> response =
                    invoiceController.getInvoiceById(CLINIC_1_ID, 40L);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        }

        @Test
        @WithMockUser(username = "receptionist1", roles = {"RECEPTIONIST"})
        @DisplayName("getInvoiceById: Receptionist from correct clinic is allowed")
        void getInvoiceById_ownClinic_receptionist_allowed() {
            ResponseEntity<InvoiceResponse> response =
                    invoiceController.getInvoiceById(CLINIC_1_ID, 40L);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        }

        @Test
        @WithMockUser(username = "doctor1", roles = {"DOCTOR"})
        @DisplayName("getInvoiceById: Doctor targeting another clinic is denied (Cross-tenant)")
        void getInvoiceById_otherClinic_doctor_denied() {
            assertThatThrownBy(() -> invoiceController.getInvoiceById(CLINIC_2_ID, 40L))
                    .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        @WithMockUser(username = "nurse1", roles = {"NURSE"})
        @DisplayName("getInvoiceById: Nurse in own clinic is denied (requires DOCTOR or RECEPTIONIST)")
        void getInvoiceById_ownClinic_nurse_denied() {
            assertThatThrownBy(() -> invoiceController.getInvoiceById(CLINIC_1_ID, 40L))
                    .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        @WithMockUser(username = "doctor1", roles = {"DOCTOR"})
        @DisplayName("getAllInvoices: Doctor from correct clinic is allowed")
        void getAllInvoices_ownClinic_doctor_allowed() {
            ResponseEntity<List<InvoiceResponse>> response =
                    invoiceController.getAllInvoices(CLINIC_1_ID);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        }

        @Test
        @WithMockUser(username = "doctor1", roles = {"DOCTOR"})
        @DisplayName("getAllInvoices: Doctor targeting another clinic is denied")
        void getAllInvoices_otherClinic_doctor_denied() {
            assertThatThrownBy(() -> invoiceController.getAllInvoices(CLINIC_2_ID))
                    .isInstanceOf(AccessDeniedException.class);
        }
    }

    @Nested
    @DisplayName("Invoice Write Security Tests")
    class WriteInvoiceSecurityTests {

        @Test
        @WithMockUser(username = "doctor1", roles = {"DOCTOR"})
        @DisplayName("createInvoice: Doctor from correct clinic is allowed")
        void createInvoice_ownClinic_doctor_allowed() {
            InvoiceCreateRequest request = new InvoiceCreateRequest();
            ResponseEntity<InvoiceResponse> response =
                    invoiceController.createInvoice(CLINIC_1_ID, request);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        }

        @Test
        @WithMockUser(username = "receptionist1", roles = {"RECEPTIONIST"})
        @DisplayName("createInvoice: Receptionist from correct clinic is allowed")
        void createInvoice_ownClinic_receptionist_allowed() {
            InvoiceCreateRequest request = new InvoiceCreateRequest();
            ResponseEntity<InvoiceResponse> response =
                    invoiceController.createInvoice(CLINIC_1_ID, request);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        }

        @Test
        @WithMockUser(username = "doctor1", roles = {"DOCTOR"})
        @DisplayName("createInvoice: Doctor targeting another clinic is denied")
        void createInvoice_otherClinic_doctor_denied() {
            InvoiceCreateRequest request = new InvoiceCreateRequest();
            assertThatThrownBy(() -> invoiceController.createInvoice(CLINIC_2_ID, request))
                    .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        @WithMockUser(username = "nurse1", roles = {"NURSE"})
        @DisplayName("createInvoice: Nurse in own clinic is denied (requires DOCTOR or RECEPTIONIST)")
        void createInvoice_ownClinic_nurse_denied() {
            InvoiceCreateRequest request = new InvoiceCreateRequest();
            assertThatThrownBy(() -> invoiceController.createInvoice(CLINIC_1_ID, request))
                    .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        @WithMockUser(username = "receptionist1", roles = {"RECEPTIONIST"})
        @DisplayName("updateInvoice: Receptionist from correct clinic is allowed")
        void updateInvoice_ownClinic_receptionist_allowed() {
            InvoiceUpdateRequest request = new InvoiceUpdateRequest();
            ResponseEntity<InvoiceResponse> response =
                    invoiceController.updateInvoice(40L, CLINIC_1_ID, request);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        }

        @Test
        @WithMockUser(username = "receptionist1", roles = {"RECEPTIONIST"})
        @DisplayName("updateInvoice: Receptionist targeting another clinic is denied")
        void updateInvoice_otherClinic_receptionist_denied() {
            InvoiceUpdateRequest request = new InvoiceUpdateRequest();
            assertThatThrownBy(() -> invoiceController.updateInvoice(40L, CLINIC_2_ID, request))
                    .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        @WithMockUser(username = "doctor1", roles = {"DOCTOR"})
        @DisplayName("deleteInvoice: Doctor from correct clinic is allowed")
        void deleteInvoice_ownClinic_doctor_allowed() {
            ResponseEntity<Void> response =
                    invoiceController.deleteInvoice(CLINIC_1_ID, 40L);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        }

        @Test
        @WithMockUser(username = "doctor1", roles = {"DOCTOR"})
        @DisplayName("deleteInvoice: Doctor targeting another clinic is denied")
        void deleteInvoice_otherClinic_doctor_denied() {
            assertThatThrownBy(() -> invoiceController.deleteInvoice(CLINIC_2_ID, 40L))
                    .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        @WithMockUser(username = "nurse1", roles = {"NURSE"})
        @DisplayName("deleteInvoice: Nurse in own clinic is denied (requires DOCTOR or RECEPTIONIST)")
        void deleteInvoice_ownClinic_nurse_denied() {
            assertThatThrownBy(() -> invoiceController.deleteInvoice(CLINIC_1_ID, 40L))
                    .isInstanceOf(AccessDeniedException.class);
        }
    }
}
