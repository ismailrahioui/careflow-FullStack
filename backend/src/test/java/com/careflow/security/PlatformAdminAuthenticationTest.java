package com.careflow.security;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;

import com.careflow.auth.AuthController;
import com.careflow.auth.LoginRequest;
import com.careflow.auth.LoginResponse;
import com.careflow.clinic.Clinic;
import com.careflow.user.Roles;
import com.careflow.user.User;
import com.careflow.user.UserRepository;

import java.util.Collections;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PlatformAdminAuthenticationTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private AuthenticationManager authenticationManager;

    @Mock
    private JWTGenerator jwtGenerator;

    private CustomUserDetailsService userDetailsService;
    private TenantSecurityService tenantSecurityService;
    private AuthController authController;

    private User platformAdmin;
    private User clinicDoctor;
    private Clinic clinic1;

    @BeforeEach
    void setUp() {
        userDetailsService = new CustomUserDetailsService(userRepository);
        tenantSecurityService = new TenantSecurityService(userRepository);
        authController = new AuthController(authenticationManager, userRepository, jwtGenerator);

        clinic1 = new Clinic();
        clinic1.setId(10L);
        clinic1.setName("Alpha Clinic");

        platformAdmin = new User();
        platformAdmin.setId(1L);
        platformAdmin.setUsername("superadmin");
        platformAdmin.setPasswordHash("hashed_admin_pass");
        platformAdmin.setFullName("Platform Admin");
        platformAdmin.setRole(Roles.PLATFORM_ADMIN);
        platformAdmin.setClinic(null); // No clinic membership
        platformAdmin.setActive(true);

        clinicDoctor = new User();
        clinicDoctor.setId(2L);
        clinicDoctor.setUsername("dr_alpha");
        clinicDoctor.setPasswordHash("hashed_doctor_pass");
        clinicDoctor.setFullName("Dr. Alpha");
        clinicDoctor.setRole(Roles.DOCTOR);
        clinicDoctor.setClinic(clinic1);
        clinicDoctor.setActive(true);
    }

    @Test
    @DisplayName("CustomUserDetailsService loads PLATFORM_ADMIN with ROLE_PLATFORM_ADMIN and no errors on null clinic")
    void loadsPlatformAdminSuccessfully() {
        when(userRepository.findByUsername("superadmin")).thenReturn(Optional.of(platformAdmin));

        UserDetails userDetails = userDetailsService.loadUserByUsername("superadmin");

        assertThat(userDetails).isNotNull();
        assertThat(userDetails.getUsername()).isEqualTo("superadmin");
        assertThat(userDetails.getPassword()).isEqualTo("hashed_admin_pass");
        assertThat(userDetails.isEnabled()).isTrue();
        assertThat(userDetails.getAuthorities())
                .extracting("authority")
                .containsExactly("ROLE_PLATFORM_ADMIN");
    }

    @Test
    @DisplayName("TenantSecurityService returns false for PLATFORM_ADMIN accessing clinic tenant endpoints")
    void platformAdminHasNoDefaultClinicAccess() {
        when(userRepository.findByUsername("superadmin")).thenReturn(Optional.of(platformAdmin));

        Authentication auth = new UsernamePasswordAuthenticationToken(
                "superadmin", "pass", Collections.singletonList(new SimpleGrantedAuthority("ROLE_PLATFORM_ADMIN")));
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(auth);
        SecurityContextHolder.setContext(context);

        try {
            boolean hasAccess = tenantSecurityService.hasClinicAccess(10L);
            assertThat(hasAccess).isFalse();
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    @DisplayName("AuthController logs in PLATFORM_ADMIN with null clinicId and ROLE_PLATFORM_ADMIN")
    void platformAdminLoginSucceedsWithNullClinicId() {
        LoginRequest request = new LoginRequest();
        request.setUsername("superadmin");
        request.setPassword("SuperPassword123!");

        Authentication authenticated = new UsernamePasswordAuthenticationToken(
                "superadmin", "SuperPassword123!",
                Collections.singletonList(new SimpleGrantedAuthority("ROLE_PLATFORM_ADMIN")));

        when(authenticationManager.authenticate(any())).thenReturn(authenticated);
        when(jwtGenerator.generateToken(authenticated)).thenReturn("jwt.token.here");
        when(userRepository.findByUsername("superadmin")).thenReturn(Optional.of(platformAdmin));

        ResponseEntity<LoginResponse> response = authController.login(request);

        assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();
        LoginResponse body = response.getBody();
        assertThat(body).isNotNull();
        assertThat(body.getUsername()).isEqualTo("superadmin");
        assertThat(body.getRole()).isEqualTo(Roles.PLATFORM_ADMIN);
        assertThat(body.getClinicId()).isNull();
        assertThat(body.getToken()).isEqualTo("jwt.token.here");
    }

    @Test
    @DisplayName("Existing clinic users continue to log in with their clinicId")
    void clinicDoctorLoginSucceedsWithClinicId() {
        LoginRequest request = new LoginRequest();
        request.setUsername("dr_alpha");
        request.setPassword("DoctorPassword123!");

        Authentication authenticated = new UsernamePasswordAuthenticationToken(
                "dr_alpha", "DoctorPassword123!",
                Collections.singletonList(new SimpleGrantedAuthority("ROLE_DOCTOR")));

        when(authenticationManager.authenticate(any())).thenReturn(authenticated);
        when(jwtGenerator.generateToken(authenticated)).thenReturn("jwt.token.doctor");
        when(userRepository.findByUsername("dr_alpha")).thenReturn(Optional.of(clinicDoctor));

        ResponseEntity<LoginResponse> response = authController.login(request);

        assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();
        LoginResponse body = response.getBody();
        assertThat(body).isNotNull();
        assertThat(body.getUsername()).isEqualTo("dr_alpha");
        assertThat(body.getRole()).isEqualTo(Roles.DOCTOR);
        assertThat(body.getClinicId()).isEqualTo(10L);
    }
}
