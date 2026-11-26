package com.careflow.clinic;

import java.util.List;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.careflow.user.Roles;
import com.careflow.user.User;
import com.careflow.user.UserNotFoundException;
import com.careflow.user.UserRepository;

@Service
public class ClinicService {

    private final ClinicRepository clinicRepository;
    private final UserRepository userRepository;

    public ClinicService(ClinicRepository clinicRepository, UserRepository userRepository) {
        this.clinicRepository = clinicRepository;
        this.userRepository = userRepository;
    }

    private User getCurrentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getPrincipal())) {
            throw new AccessDeniedException("User is not authenticated");
        }
        return userRepository.findByUsername(auth.getName())
                .orElseThrow(() -> new UserNotFoundException("User not found: " + auth.getName()));
    }

    private void verifyClinicAccess(Long clinicId) {
        User currentUser = getCurrentUser();
        if (currentUser.getClinic() == null || !currentUser.getClinic().getId().equals(clinicId)) {
            throw new AccessDeniedException("You do not have access to this clinic.");
        }
    }

    private void verifyClinicAccessAndDoctorRole(Long clinicId) {
        User currentUser = getCurrentUser();
        if (currentUser.getRole() != Roles.DOCTOR) {
            throw new AccessDeniedException("Only doctors are permitted to perform this operation.");
        }
        if (currentUser.getClinic() == null || !currentUser.getClinic().getId().equals(clinicId)) {
            throw new AccessDeniedException("You do not have access to this clinic.");
        }
    }

    private ClinicResponse toResponse(Clinic clinic) {
        ClinicResponse response = new ClinicResponse();

        response.setId(clinic.getId());
        response.setName(clinic.getName());
        response.setClinicType(clinic.getClinicType());
        response.setAddress(clinic.getAddress());
        response.setEmail(clinic.getEmail());
        response.setPhone(clinic.getPhone());
        response.setLogoUrl(clinic.getLogoUrl());
        response.setRegistrationNumber(clinic.getRegistrationNumber());
        response.setCreatedAt(clinic.getCreatedAt());

        return response;
    }

    @Transactional
    public ClinicResponse createClinic(ClinicCreateRequest request) {
        User currentUser = getCurrentUser();
        if (currentUser.getRole() != Roles.DOCTOR) {
            throw new AccessDeniedException("Only doctors are permitted to create clinics.");
        }

        if (currentUser.getClinic() != null) {
            throw new IllegalStateException("Doctor already belongs to a clinic and cannot create an additional clinic.");
        }

        Clinic clinic = new Clinic();

        clinic.setName(request.getName());
        clinic.setClinicType(request.getClinicType());
        clinic.setAddress(request.getAddress());
        clinic.setEmail(request.getEmail());
        clinic.setPhone(request.getPhone());
        clinic.setLogoUrl(request.getLogoUrl());
        clinic.setRegistrationNumber(request.getRegistrationNumber());

        Clinic savedClinic = clinicRepository.save(clinic);

        // Associate creator doctor as clinic administrator
        currentUser.setClinic(savedClinic);
        userRepository.save(currentUser);

        return toResponse(savedClinic);
    }

    public ClinicResponse getClinicById(Long id) {
        verifyClinicAccess(id);

        Clinic clinic = clinicRepository.findById(id)
                .orElseThrow(() -> new ClinicNotFoundException("Clinic not found"));
        return toResponse(clinic);
    }

    public List<ClinicResponse> getAllClinics() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getPrincipal())) {
            throw new AccessDeniedException("User is not authenticated");
        }
        boolean isPlatformAdmin = auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_PLATFORM_ADMIN".equals(a.getAuthority()));
        if (!isPlatformAdmin) {
            throw new AccessDeniedException("Only platform administrators may list all clinics.");
        }

        List<Clinic> clinics = clinicRepository.findAll();
        return clinics.stream().map(this::toResponse).toList();
    }

    @Transactional
    public ClinicResponse deleteClinic(Long id) {
        verifyClinicAccessAndDoctorRole(id);

        Clinic clinic = clinicRepository.findById(id)
                .orElseThrow(() -> new ClinicNotFoundException("Clinic not found"));
        clinicRepository.delete(clinic);
        return toResponse(clinic);
    }

    @Transactional
    public ClinicResponse updateClinic(Long id, ClinicUpdateRequest request) {
        verifyClinicAccessAndDoctorRole(id);

        Clinic existingClinic = clinicRepository.findById(id)
                .orElseThrow(() -> new ClinicNotFoundException("Clinic not found"));

        existingClinic.setName(request.getName());
        existingClinic.setClinicType(request.getClinicType());
        existingClinic.setAddress(request.getAddress());
        existingClinic.setPhone(request.getPhone());
        existingClinic.setEmail(request.getEmail());
        existingClinic.setLogoUrl(request.getLogoUrl());
        existingClinic.setRegistrationNumber(request.getRegistrationNumber());

        Clinic updatedClinic = clinicRepository.save(existingClinic);

        return toResponse(updatedClinic);
    }

}
