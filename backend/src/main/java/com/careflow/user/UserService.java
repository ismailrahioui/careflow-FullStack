package com.careflow.user;

import java.util.List;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.careflow.clinic.Clinic;
import com.careflow.clinic.ClinicNotFoundException;
import com.careflow.clinic.ClinicRepository;

@Service
public class UserService {
    private final UserRepository userRepository;
    private final ClinicRepository clinicRepository;
    private final PasswordEncoder passwordEncoder;

    public UserService(ClinicRepository clinicRepository, UserRepository userRepository,
            PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.clinicRepository = clinicRepository;
        this.passwordEncoder = passwordEncoder;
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

    public UserResponse toResponse(User user) {
        UserResponse response = new UserResponse();

        response.setId(user.getId());
        if (user.getClinic() != null) {
            response.setClinicId(user.getClinic().getId());
        }
        response.setFullname(user.getFullName());
        response.setUsername(user.getUsername());
        response.setRole(user.getRole());
        response.setActive(user.isActive());
        response.setCreatedAt(user.getCreatedAt());

        return response;
    }

    @Transactional
    public UserResponse createUser(Long clinicId, UserCreateRequest request) {
        verifyClinicAccess(clinicId);

        if (request.getClinicId() != null && !request.getClinicId().equals(clinicId)) {
            throw new AccessDeniedException("Request clinic ID does not match path clinic ID.");
        }

        User currentUser = getCurrentUser();
        if (request.getRole() == Roles.PLATFORM_ADMIN) {
            throw new AccessDeniedException("Platform administrator accounts cannot be created through clinic user management.");
        }
        if (currentUser.getRole() != Roles.DOCTOR && request.getRole() == Roles.DOCTOR) {
            throw new AccessDeniedException("Only doctors are permitted to create Doctor accounts.");
        }

        Clinic clinic = clinicRepository.findById(clinicId)
                .orElseThrow(() -> new ClinicNotFoundException("Clinic Not Found"));

        if (userRepository.existsByUsername(request.getUsername())) {
            throw new IllegalArgumentException("An account with this username already exists.");
        }

        User user = new User();
        user.setClinic(clinic);
        user.setFullName(request.getFullname());
        user.setUsername(request.getUsername());
        user.setRole(request.getRole());
        user.setActive(true);
        String encryptedPassword = passwordEncoder.encode(request.getPassword());
        user.setPasswordHash(encryptedPassword);

        User savedUser = userRepository.save(user);
        return toResponse(savedUser);
    }

    public UserResponse getUserById(Long id, Long clinicId) {
        verifyClinicAccess(clinicId);

        User user = userRepository.findByIdAndClinicId(id, clinicId)
                .orElseThrow(() -> new UserNotFoundException("User not Found"));

        return toResponse(user);
    }

    public List<UserResponse> getAllUsers(Long clinicId) {
        verifyClinicAccess(clinicId);

        List<User> users = userRepository.findAllByClinicId(clinicId);

        return users.stream()
                .map(this::toResponse).toList();
    }

    @Transactional
    public UserResponse deleteUser(Long id, Long clinicId) {
        verifyClinicAccess(clinicId);

        User currentUser = getCurrentUser();
        User userToDelete = userRepository.findByIdAndClinicId(id, clinicId)
                .orElseThrow(() -> new UserNotFoundException("User not Found"));

        // Safeguard 1: Prevent user from deleting their own account
        if (currentUser.getId().equals(userToDelete.getId())) {
            throw new IllegalStateException("Users cannot delete their own account.");
        }

        // Safeguard 2: Prevent a receptionist from deleting a doctor account
        if (currentUser.getRole() == Roles.RECEPTIONIST && userToDelete.getRole() == Roles.DOCTOR) {
            throw new AccessDeniedException("Receptionists are not permitted to delete Doctor accounts.");
        }

        // Safeguard 3: Prevent deleting the last remaining doctor in the clinic
        if (userToDelete.getRole() == Roles.DOCTOR) {
            long doctorCount = userRepository.findAllByClinicId(clinicId).stream()
                    .filter(u -> u.getRole() == Roles.DOCTOR)
                    .count();
            if (doctorCount <= 1) {
                throw new IllegalStateException("Cannot delete the only remaining doctor in the clinic.");
            }
        }

        userRepository.delete(userToDelete);

        return toResponse(userToDelete);
    }

    @Transactional
    public UserResponse updateUser(Long id, Long clinicId, UserUpdateRequest request) {
        verifyClinicAccess(clinicId);

        User currentUser = getCurrentUser();
        User existingUser = userRepository.findByIdAndClinicId(id, clinicId)
                .orElseThrow(() -> new UserNotFoundException("User Not Found"));

        boolean isSelf = currentUser.getId().equals(existingUser.getId());

        if (!isSelf) {
            // Receptionists cannot modify another user's credentials or account fields
            if (currentUser.getRole() == Roles.RECEPTIONIST) {
                throw new AccessDeniedException("Receptionists are not permitted to modify other users' accounts.");
            }

            // Doctors cannot modify another doctor's credentials
            if (existingUser.getRole() == Roles.DOCTOR) {
                throw new AccessDeniedException("Doctors are not permitted to modify another doctor's account credentials.");
            }
        }

        if (!existingUser.getUsername().equals(request.getUsername()) && userRepository.existsByUsername(request.getUsername())) {
            throw new IllegalArgumentException("An account with this username already exists.");
        }

        existingUser.setFullName(request.getFullname());
        existingUser.setUsername(request.getUsername());

        String encryptedPassword = passwordEncoder.encode(request.getPassword());
        existingUser.setPasswordHash(encryptedPassword);

        User savedUser = userRepository.save(existingUser);
        return toResponse(savedUser);
    }

}
