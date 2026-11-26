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
@ContextConfiguration(classes = PaymentControllerSecurityTest.TestSecurityConfig.class)
class PaymentControllerSecurityTest {

    @Autowired
    private PaymentController paymentController;

    @Autowired
    private PaymentService paymentService;

    @Autowired
    private UserRepository userRepository;

    private static final Long CLINIC_1_ID = 1L;
    private static final Long CLINIC_2_ID = 2L;

    @Configuration
    @EnableMethodSecurity
    static class TestSecurityConfig {

        @Bean
        public PaymentService paymentService() {
            return Mockito.mock(PaymentService.class);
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
        public PaymentController paymentController(PaymentService paymentService) {
            return new PaymentController(paymentService);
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

        PaymentResponse mockResponse = new PaymentResponse();
        mockResponse.setId(60L);
        mockResponse.setAmount(BigDecimal.valueOf(100.00));

        when(paymentService.createPayment(eq(CLINIC_1_ID), any())).thenReturn(mockResponse);
        when(paymentService.getPaymentById(eq(CLINIC_1_ID), eq(60L))).thenReturn(mockResponse);
        when(paymentService.getAllPayments(eq(CLINIC_1_ID))).thenReturn(Collections.singletonList(mockResponse));
    }

    @Nested
    @DisplayName("Payment Read Security Tests")
    class ReadPaymentSecurityTests {

        @Test
        @WithMockUser(username = "nurse1", roles = {"NURSE"})
        @DisplayName("getPaymentById: Nurse from correct clinic is allowed")
        void getPaymentById_ownClinic_nurse_allowed() {
            ResponseEntity<PaymentResponse> response =
                    paymentController.getPaymentById(CLINIC_1_ID, 60L);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        }

        @Test
        @WithMockUser(username = "doctor1", roles = {"DOCTOR"})
        @DisplayName("getPaymentById: Doctor from correct clinic is allowed")
        void getPaymentById_ownClinic_doctor_allowed() {
            ResponseEntity<PaymentResponse> response =
                    paymentController.getPaymentById(CLINIC_1_ID, 60L);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        }

        @Test
        @WithMockUser(username = "receptionist1", roles = {"RECEPTIONIST"})
        @DisplayName("getPaymentById: Receptionist from correct clinic is allowed")
        void getPaymentById_ownClinic_receptionist_allowed() {
            ResponseEntity<PaymentResponse> response =
                    paymentController.getPaymentById(CLINIC_1_ID, 60L);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        }

        @Test
        @WithMockUser(username = "doctor1", roles = {"DOCTOR"})
        @DisplayName("getPaymentById: Doctor targeting another clinic is denied (Cross-tenant)")
        void getPaymentById_otherClinic_doctor_denied() {
            assertThatThrownBy(() -> paymentController.getPaymentById(CLINIC_2_ID, 60L))
                    .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        @WithMockUser(username = "nurse1", roles = {"NURSE"})
        @DisplayName("getAllPayments: Nurse from correct clinic is allowed")
        void getAllPayments_ownClinic_nurse_allowed() {
            ResponseEntity<List<PaymentResponse>> response =
                    paymentController.getAllPayments(CLINIC_1_ID);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        }

        @Test
        @WithMockUser(username = "nurse1", roles = {"NURSE"})
        @DisplayName("getAllPayments: Nurse targeting another clinic is denied")
        void getAllPayments_otherClinic_nurse_denied() {
            assertThatThrownBy(() -> paymentController.getAllPayments(CLINIC_2_ID))
                    .isInstanceOf(AccessDeniedException.class);
        }
    }

    @Nested
    @DisplayName("Payment Write Security Tests")
    class WritePaymentSecurityTests {

        @Test
        @WithMockUser(username = "doctor1", roles = {"DOCTOR"})
        @DisplayName("createPayment: Doctor from correct clinic is allowed")
        void createPayment_ownClinic_doctor_allowed() {
            PaymentRequest request = new PaymentRequest();
            ResponseEntity<PaymentResponse> response =
                    paymentController.createPayment(CLINIC_1_ID, request);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        }

        @Test
        @WithMockUser(username = "receptionist1", roles = {"RECEPTIONIST"})
        @DisplayName("createPayment: Receptionist from correct clinic is allowed")
        void createPayment_ownClinic_receptionist_allowed() {
            PaymentRequest request = new PaymentRequest();
            ResponseEntity<PaymentResponse> response =
                    paymentController.createPayment(CLINIC_1_ID, request);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        }

        @Test
        @WithMockUser(username = "doctor1", roles = {"DOCTOR"})
        @DisplayName("createPayment: Doctor targeting another clinic is denied")
        void createPayment_otherClinic_doctor_denied() {
            PaymentRequest request = new PaymentRequest();
            assertThatThrownBy(() -> paymentController.createPayment(CLINIC_2_ID, request))
                    .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        @WithMockUser(username = "nurse1", roles = {"NURSE"})
        @DisplayName("createPayment: Nurse in own clinic is denied (requires DOCTOR or RECEPTIONIST)")
        void createPayment_ownClinic_nurse_denied() {
            PaymentRequest request = new PaymentRequest();
            assertThatThrownBy(() -> paymentController.createPayment(CLINIC_1_ID, request))
                    .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        @WithMockUser(username = "doctor1", roles = {"DOCTOR"})
        @DisplayName("deletePayment: Doctor from correct clinic is allowed")
        void deletePayment_ownClinic_doctor_allowed() {
            ResponseEntity<Void> response =
                    paymentController.deletePayment(CLINIC_1_ID, 60L);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        }

        @Test
        @WithMockUser(username = "receptionist1", roles = {"RECEPTIONIST"})
        @DisplayName("deletePayment: Receptionist from correct clinic is allowed")
        void deletePayment_ownClinic_receptionist_allowed() {
            ResponseEntity<Void> response =
                    paymentController.deletePayment(CLINIC_1_ID, 60L);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        }

        @Test
        @WithMockUser(username = "doctor1", roles = {"DOCTOR"})
        @DisplayName("deletePayment: Doctor targeting another clinic is denied")
        void deletePayment_otherClinic_doctor_denied() {
            assertThatThrownBy(() -> paymentController.deletePayment(CLINIC_2_ID, 60L))
                    .isInstanceOf(AccessDeniedException.class);
        }

        @Test
        @WithMockUser(username = "nurse1", roles = {"NURSE"})
        @DisplayName("deletePayment: Nurse in own clinic is denied (requires DOCTOR or RECEPTIONIST)")
        void deletePayment_ownClinic_nurse_denied() {
            assertThatThrownBy(() -> paymentController.deletePayment(CLINIC_1_ID, 60L))
                    .isInstanceOf(AccessDeniedException.class);
        }
    }
}
