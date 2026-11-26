package com.careflow.clinic;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/clinics")
public class ClinicController {

    private final ClinicService clinicService;

    public ClinicController(ClinicService clinicService) {
        this.clinicService = clinicService;
    }

    @GetMapping("/{id}")
    @PreAuthorize("@tenantSecurity.hasClinicAccess(#id)")
    public ResponseEntity<ClinicResponse> getClinicById(@PathVariable Long id) {
        ClinicResponse clinic = clinicService.getClinicById(id);
        return ResponseEntity.ok(clinic);
    }

    @GetMapping
    @PreAuthorize("hasRole('PLATFORM_ADMIN')")
    public ResponseEntity<List<ClinicResponse>> getAllClinics() {
        List<ClinicResponse> clinics = clinicService.getAllClinics();
        return ResponseEntity.ok(clinics);
    }

    @PostMapping
    @PreAuthorize("hasRole('DOCTOR')")
    public ResponseEntity<ClinicResponse> createClinic(@Valid @RequestBody ClinicCreateRequest request) {
        ClinicResponse savedClinic = clinicService.createClinic(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(savedClinic);
    }

    @PutMapping("/{id}")
    @PreAuthorize("@tenantSecurity.hasClinicAccess(#id) and hasRole('DOCTOR')")
    public ResponseEntity<ClinicResponse> updateClinic(@PathVariable Long id,
            @Valid @RequestBody ClinicUpdateRequest request) {
        ClinicResponse updateClinic = clinicService.updateClinic(id, request);
        return ResponseEntity.ok(updateClinic);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("@tenantSecurity.hasClinicAccess(#id) and hasRole('DOCTOR')")
    public ResponseEntity<Void> deleteClinic(@PathVariable Long id) {
        clinicService.deleteClinic(id);
        return ResponseEntity.noContent().build();
    }

}
