package com.careflow.clinic;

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

import com.careflow.user.Roles;
import com.careflow.user.User;
import com.careflow.user.UserRepository;

import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ClinicServiceSecurityTest {

    @Mock
    private ClinicRepository clinicRepository;

    @Mock
    private UserRepository userRepository;

    private ClinicService clinicService;

    private static final Long CLINIC_1_ID = 1L;
    private static final Long CLINIC_2_ID = 2L;

    private Clinic clinic1;
    private Clinic clinic2;
    private User doctor1;
    private User doctorWithoutClinic;
    private User receptionist1;
    private User nurse1;
    private User otherClinicDoctor;
    private User platformAdminUser;

    @BeforeEach
    void setUp() {
        clinicService = new ClinicService(clinicRepository, userRepository);

        clinic1 = new Clinic();
        clinic1.setId(CLINIC_1_ID);
        clinic1.setName("Clinic Alpha");
        clinic1.setClinicType(ClinicType.GENERAL_PRACTICE);
        clinic1.setAddress("123 Alpha St");
        clinic1.setPhone("0600000001");
        clinic1.setRegistrationNumber("REG-ALPHA");
        clinic1.setCreatedAt(Instant.now());

        clinic2 = new Clinic();
        clinic2.setId(CLINIC_2_ID);
        clinic2.setName("Clinic Beta");
        clinic2.setClinicType(ClinicType.DENTAL);
        clinic2.setAddress("456 Beta St");
        clinic2.setPhone("0600000002");
        clinic2.setRegistrationNumber("REG-BETA");
        clinic2.setCreatedAt(Instant.now());

        doctor1 = new User();
        doctor1.setId(101L);
        doctor1.setUsername("doctor1");
        doctor1.setRole(Roles.DOCTOR);
        doctor1.setClinic(clinic1);

        doctorWithoutClinic = new User();
        doctorWithoutClinic.setId(105L);
        doctorWithoutClinic.setUsername("doctorNoClinic");
        doctorWithoutClinic.setRole(Roles.DOCTOR);
        doctorWithoutClinic.setClinic(null);

        receptionist1 = new User();
        receptionist1.setId(102L);
        receptionist1.setUsername("receptionist1");
        receptionist1.setRole(Roles.RECEPTIONIST);
        receptionist1.setClinic(clinic1);

        nurse1 = new User();
        nurse1.setId(103L);
        nurse1.setUsername("nurse1");
        nurse1.setRole(Roles.NURSE);
        nurse1.setClinic(clinic1);

        otherClinicDoctor = new User();
        otherClinicDoctor.setId(201L);
        otherClinicDoctor.setUsername("doctor2");
        otherClinicDoctor.setRole(Roles.DOCTOR);
        otherClinicDoctor.setClinic(clinic2);

        platformAdminUser = new User();
        platformAdminUser.setId(999L);
        platformAdminUser.setUsername("superadmin");
        platformAdminUser.setRole(Roles.PLATFORM_ADMIN);

        lenient().when(userRepository.findByUsername("doctor1")).thenReturn(Optional.of(doctor1));
        lenient().when(userRepository.findByUsername("doctorNoClinic")).thenReturn(Optional.of(doctorWithoutClinic));
        lenient().when(userRepository.findByUsername("receptionist1")).thenReturn(Optional.of(receptionist1));
        lenient().when(userRepository.findByUsername("nurse1")).thenReturn(Optional.of(nurse1));
        lenient().when(userRepository.findByUsername("doctor2")).thenReturn(Optional.of(otherClinicDoctor));
        lenient().when(userRepository.findByUsername("superadmin")).thenReturn(Optional.of(platformAdminUser));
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
    @DisplayName("Clinic Creation Authorization & Association")
    class CreateClinicServiceTests {

        @Test
        @DisplayName("Doctor without clinic creates clinic and becomes associated as administrator")
        void doctorWithoutClinic_createsAndBecomesAssociated() {
            authenticateAs(doctorWithoutClinic);

            ClinicCreateRequest request = new ClinicCreateRequest();
            request.setName("New Clinic");
            request.setClinicType(ClinicType.GENERAL_PRACTICE);
            request.setAddress("789 Gamma St");
            request.setPhone("0600000003");
            request.setRegistrationNumber("REG-GAMMA");

            when(clinicRepository.save(any(Clinic.class))).thenAnswer(inv -> {
                Clinic c = inv.getArgument(0);
                c.setId(301L);
                return c;
            });

            ClinicResponse response = clinicService.createClinic(request);
            assertThat(response).isNotNull();
            assertThat(response.getId()).isEqualTo(301L);
            assertThat(doctorWithoutClinic.getClinic()).isNotNull();
            assertThat(doctorWithoutClinic.getClinic().getId()).isEqualTo(301L);
            verify(userRepository).save(doctorWithoutClinic);
        }

        @Test
        @DisplayName("Doctor who already belongs to a clinic is rejected from creating an additional clinic")
        void doctorWithExistingClinic_throwsIllegalStateException() {
            authenticateAs(doctor1);

            ClinicCreateRequest request = new ClinicCreateRequest();
            request.setName("Branch Clinic");
            request.setClinicType(ClinicType.GENERAL_PRACTICE);
            request.setAddress("999 Delta St");
            request.setPhone("0600000004");
            request.setRegistrationNumber("REG-DELTA");

            assertThatThrownBy(() -> clinicService.createClinic(request))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("Doctor already belongs to a clinic and cannot create an additional clinic");
        }

        @Test
        @DisplayName("NURSE is rejected at service layer from creating clinic")
        void nurse_throwsAccessDeniedException() {
            authenticateAs(nurse1);

            ClinicCreateRequest request = new ClinicCreateRequest();
            request.setName("Nurse Clinic");
            request.setClinicType(ClinicType.GENERAL_PRACTICE);
            request.setAddress("123 St");
            request.setPhone("0600000000");
            request.setRegistrationNumber("REG-NURSE");

            assertThatThrownBy(() -> clinicService.createClinic(request))
                    .isInstanceOf(AccessDeniedException.class)
                    .hasMessageContaining("Only doctors are permitted to create clinics");
        }

        @Test
        @DisplayName("RECEPTIONIST is rejected at service layer from creating clinic")
        void receptionist_throwsAccessDeniedException() {
            authenticateAs(receptionist1);

            ClinicCreateRequest request = new ClinicCreateRequest();
            request.setName("Receptionist Clinic");
            request.setClinicType(ClinicType.GENERAL_PRACTICE);
            request.setAddress("123 St");
            request.setPhone("0600000000");
            request.setRegistrationNumber("REG-RECEP");

            assertThatThrownBy(() -> clinicService.createClinic(request))
                    .isInstanceOf(AccessDeniedException.class)
                    .hasMessageContaining("Only doctors are permitted to create clinics");
        }

        @Test
        @DisplayName("Unauthenticated caller is rejected")
        void unauthenticated_throwsAccessDeniedException() {
            SecurityContextHolder.clearContext();

            ClinicCreateRequest request = new ClinicCreateRequest();
            request.setName("Anon Clinic");
            request.setClinicType(ClinicType.GENERAL_PRACTICE);
            request.setAddress("123 St");
            request.setPhone("0600000000");
            request.setRegistrationNumber("REG-ANON");

            assertThatThrownBy(() -> clinicService.createClinic(request))
                    .isInstanceOf(AccessDeniedException.class)
                    .hasMessageContaining("User is not authenticated");
        }
    }

    @Nested
    @DisplayName("List All Clinics Authorization")
    class GetAllClinicsServiceTests {

        @Test
        @DisplayName("Platform administrator is allowed to list all clinics")
        void platformAdmin_isAllowed() {
            authenticateAs(platformAdminUser);

            when(clinicRepository.findAll()).thenReturn(List.of(clinic1, clinic2));

            List<ClinicResponse> result = clinicService.getAllClinics();
            assertThat(result).hasSize(2);
        }

        @Test
        @DisplayName("Ordinary DOCTOR is rejected from listing all clinics")
        void doctor_throwsAccessDeniedException() {
            authenticateAs(doctor1);

            assertThatThrownBy(() -> clinicService.getAllClinics())
                    .isInstanceOf(AccessDeniedException.class)
                    .hasMessageContaining("Only platform administrators may list all clinics");
        }

        @Test
        @DisplayName("Ordinary NURSE is rejected from listing all clinics")
        void nurse_throwsAccessDeniedException() {
            authenticateAs(nurse1);

            assertThatThrownBy(() -> clinicService.getAllClinics())
                    .isInstanceOf(AccessDeniedException.class)
                    .hasMessageContaining("Only platform administrators may list all clinics");
        }

        @Test
        @DisplayName("Ordinary RECEPTIONIST is rejected from listing all clinics")
        void receptionist_throwsAccessDeniedException() {
            authenticateAs(receptionist1);

            assertThatThrownBy(() -> clinicService.getAllClinics())
                    .isInstanceOf(AccessDeniedException.class)
                    .hasMessageContaining("Only platform administrators may list all clinics");
        }
    }

    @Nested
    @DisplayName("Get Clinic By ID Authorization")
    class GetClinicByIdServiceTests {

        @Test
        @DisplayName("User from same clinic is allowed")
        void sameClinicUser_isAllowed() {
            authenticateAs(nurse1);

            when(clinicRepository.findById(CLINIC_1_ID)).thenReturn(Optional.of(clinic1));

            ClinicResponse response = clinicService.getClinicById(CLINIC_1_ID);
            assertThat(response).isNotNull();
            assertThat(response.getId()).isEqualTo(CLINIC_1_ID);
        }

        @Test
        @DisplayName("User from different clinic is rejected")
        void crossClinicUser_throwsAccessDeniedException() {
            authenticateAs(otherClinicDoctor);

            assertThatThrownBy(() -> clinicService.getClinicById(CLINIC_1_ID))
                    .isInstanceOf(AccessDeniedException.class)
                    .hasMessageContaining("You do not have access to this clinic");
        }
    }

    @Nested
    @DisplayName("Update Clinic Authorization")
    class UpdateClinicServiceTests {

        @Test
        @DisplayName("DOCTOR from target clinic updates clinic successfully")
        void sameClinicDoctor_succeeds() {
            authenticateAs(doctor1);

            when(clinicRepository.findById(CLINIC_1_ID)).thenReturn(Optional.of(clinic1));
            when(clinicRepository.save(any(Clinic.class))).thenAnswer(inv -> inv.getArgument(0));

            ClinicUpdateRequest request = new ClinicUpdateRequest();
            request.setName("Alpha Clinic Renamed");
            request.setClinicType(ClinicType.GENERAL_PRACTICE);
            request.setAddress("New Address");
            request.setPhone("0600000099");
            request.setRegistrationNumber("REG-ALPHA");

            ClinicResponse response = clinicService.updateClinic(CLINIC_1_ID, request);
            assertThat(response).isNotNull();
            assertThat(response.getName()).isEqualTo("Alpha Clinic Renamed");
        }

        @Test
        @DisplayName("NURSE from target clinic is rejected from updating clinic")
        void sameClinicNurse_throwsAccessDeniedException() {
            authenticateAs(nurse1);

            ClinicUpdateRequest request = new ClinicUpdateRequest();
            request.setName("Hacked Name");
            request.setClinicType(ClinicType.GENERAL_PRACTICE);
            request.setAddress("New Address");
            request.setPhone("0600000099");
            request.setRegistrationNumber("REG-ALPHA");

            assertThatThrownBy(() -> clinicService.updateClinic(CLINIC_1_ID, request))
                    .isInstanceOf(AccessDeniedException.class)
                    .hasMessageContaining("Only doctors are permitted to perform this operation");
        }

        @Test
        @DisplayName("RECEPTIONIST from target clinic is rejected from updating clinic")
        void sameClinicReceptionist_throwsAccessDeniedException() {
            authenticateAs(receptionist1);

            ClinicUpdateRequest request = new ClinicUpdateRequest();
            request.setName("Hacked Name");
            request.setClinicType(ClinicType.GENERAL_PRACTICE);
            request.setAddress("New Address");
            request.setPhone("0600000099");
            request.setRegistrationNumber("REG-ALPHA");

            assertThatThrownBy(() -> clinicService.updateClinic(CLINIC_1_ID, request))
                    .isInstanceOf(AccessDeniedException.class)
                    .hasMessageContaining("Only doctors are permitted to perform this operation");
        }

        @Test
        @DisplayName("DOCTOR from different clinic is rejected from updating clinic")
        void crossClinicDoctor_throwsAccessDeniedException() {
            authenticateAs(otherClinicDoctor);

            ClinicUpdateRequest request = new ClinicUpdateRequest();
            request.setName("Cross Clinic Update");
            request.setClinicType(ClinicType.GENERAL_PRACTICE);
            request.setAddress("New Address");
            request.setPhone("0600000099");
            request.setRegistrationNumber("REG-ALPHA");

            assertThatThrownBy(() -> clinicService.updateClinic(CLINIC_1_ID, request))
                    .isInstanceOf(AccessDeniedException.class)
                    .hasMessageContaining("You do not have access to this clinic");
        }
    }

    @Nested
    @DisplayName("Delete Clinic Authorization")
    class DeleteClinicServiceTests {

        @Test
        @DisplayName("DOCTOR from target clinic is allowed to delete clinic")
        void sameClinicDoctor_succeeds() {
            authenticateAs(doctor1);

            when(clinicRepository.findById(CLINIC_1_ID)).thenReturn(Optional.of(clinic1));

            ClinicResponse response = clinicService.deleteClinic(CLINIC_1_ID);
            assertThat(response).isNotNull();
            verify(clinicRepository).delete(clinic1);
        }

        @Test
        @DisplayName("NURSE from target clinic is rejected from deleting clinic")
        void sameClinicNurse_throwsAccessDeniedException() {
            authenticateAs(nurse1);

            assertThatThrownBy(() -> clinicService.deleteClinic(CLINIC_1_ID))
                    .isInstanceOf(AccessDeniedException.class)
                    .hasMessageContaining("Only doctors are permitted to perform this operation");
        }

        @Test
        @DisplayName("RECEPTIONIST from target clinic is rejected from deleting clinic")
        void sameClinicReceptionist_throwsAccessDeniedException() {
            authenticateAs(receptionist1);

            assertThatThrownBy(() -> clinicService.deleteClinic(CLINIC_1_ID))
                    .isInstanceOf(AccessDeniedException.class)
                    .hasMessageContaining("Only doctors are permitted to perform this operation");
        }

        @Test
        @DisplayName("DOCTOR from another clinic is rejected from deleting clinic")
        void crossClinicDoctor_throwsAccessDeniedException() {
            authenticateAs(otherClinicDoctor);

            assertThatThrownBy(() -> clinicService.deleteClinic(CLINIC_1_ID))
                    .isInstanceOf(AccessDeniedException.class)
                    .hasMessageContaining("You do not have access to this clinic");
        }
    }
}
