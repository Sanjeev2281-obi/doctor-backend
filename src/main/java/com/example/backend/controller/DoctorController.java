package com.example.backend.controller;

import com.example.backend.dto.CreateDoctorRequest;
import com.example.backend.dto.DoctorResponse;
import com.example.backend.entity.Appointment;
import com.example.backend.entity.Doctor;
import com.example.backend.entity.PaymentStatus;
import com.example.backend.entity.Role;
import com.example.backend.repository.AppointmentRepository;
import com.example.backend.repository.DoctorRepository;
import com.example.backend.repository.UserRepository;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.bind.annotation.GetMapping;

import java.text.SimpleDateFormat;
import java.util.*;

@RestController
@RequestMapping("/api/doctors")
public class DoctorController {

    @Autowired
    private DoctorRepository doctorRepository;

    @Autowired
    private AppointmentRepository appointmentRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> createDoctor(@Valid @RequestBody CreateDoctorRequest request) {
        String normalizedEmail = request.getEmail().trim();
        if (!userRepository.findByEmail(normalizedEmail).isEmpty()
                || doctorRepository.findByEmail(normalizedEmail).isPresent()) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(Map.of(
                            "error", "Email already registered",
                            "message", "An account already exists with this email."
                    ));
        }

        Doctor doctor = new Doctor();
        doctor.setName(request.getName().trim());
        doctor.setEmail(normalizedEmail);
        doctor.setPassword(passwordEncoder.encode(request.getPassword()));
        doctor.setSpeciality(request.getSpeciality().trim());
        doctor.setExperience(request.getExperience().trim());
        doctor.setDegree(request.getDegree().trim());
        doctor.setFees(request.getFees());
        doctor.setAbout(request.getAbout() != null ? request.getAbout().trim() : "");
        doctor.setImage(request.getImage() != null && !request.getImage().isBlank() ? request.getImage().trim() : "doc1");
        doctor.setAvailable(request.isAvailable());
        doctor.setRole(Role.DOCTOR);
        if (request.getAddress() != null) {
            doctor.setAddress(new Doctor.Address(
                    request.getAddress().getLine1() != null ? request.getAddress().getLine1().trim() : "",
                    request.getAddress().getLine2() != null ? request.getAddress().getLine2().trim() : ""
            ));
        }

        Doctor saved = doctorRepository.save(doctor);
        return ResponseEntity.status(HttpStatus.CREATED).body(DoctorResponse.from(saved));
    }

    @PutMapping("/{id}/availability")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<?> toggleDoctorAvailability(@PathVariable Long id) {
        Optional<Doctor> doctorOpt = doctorRepository.findById(id);
        if (doctorOpt.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        Doctor doctor = doctorOpt.get();
        doctor.setAvailable(!doctor.isAvailable());
        Doctor saved = doctorRepository.save(doctor);
        return ResponseEntity.ok(DoctorResponse.from(saved));
    }

    @GetMapping
    public List<DoctorResponse> getAllDoctors() {
        return doctorRepository.findAll().stream()
                .map(DoctorResponse::from)
                .toList();
    }

    @GetMapping("/{id}")
    public ResponseEntity<DoctorResponse> getDoctorById(@PathVariable Long id) {
        return doctorRepository.findById(id)
                .map(DoctorResponse::from)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('DOCTOR')")
    public ResponseEntity<?> updateDoctorProfile(
            @PathVariable Long id,
            @RequestBody Doctor updatedDetails,
            Authentication authentication) {
        Optional<Doctor> existingOpt = doctorRepository.findById(id);
        if (existingOpt.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        Doctor existing = existingOpt.get();
        if (!isDoctorOwner(existing, authentication)) {
            return forbiddenResponse("You are not authorized to update this doctor profile.");
        }

        existing.setName(updatedDetails.getName());
        if (updatedDetails.getSpeciality() != null && !updatedDetails.getSpeciality().isBlank()) {
            existing.setSpeciality(updatedDetails.getSpeciality().trim());
        }
        if (updatedDetails.getDegree() != null && !updatedDetails.getDegree().isBlank()) {
            existing.setDegree(updatedDetails.getDegree().trim());
        }
        if (updatedDetails.getImage() != null && !updatedDetails.getImage().isBlank()) {
            existing.setImage(updatedDetails.getImage().trim());
        }
        existing.setExperience(updatedDetails.getExperience());
        existing.setFees(updatedDetails.getFees());
        existing.setAbout(updatedDetails.getAbout());
        existing.setAvailable(updatedDetails.isAvailable());
        if (updatedDetails.getAddress() != null) {
            existing.setAddress(updatedDetails.getAddress());
        }
        Doctor saved = doctorRepository.save(existing);
        return ResponseEntity.ok(DoctorResponse.from(saved));
    }

    @GetMapping("/{id}/appointments")
    @PreAuthorize("hasRole('DOCTOR')")
    public ResponseEntity<?> getDoctorAppointments(@PathVariable Long id, Authentication authentication) {
        Optional<Doctor> doctorOpt = doctorRepository.findById(id);
        if (doctorOpt.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        if (!isDoctorOwner(doctorOpt.get(), authentication)) {
            return forbiddenResponse("You are not authorized to access these appointments.");
        }
        return ResponseEntity.ok(appointmentRepository.findByDoctorId(id));
    }

    @GetMapping("/{id}/dashboard")
    @PreAuthorize("hasRole('DOCTOR')")
    public ResponseEntity<?> getDoctorDashboard(@PathVariable Long id, Authentication authentication) {
        Optional<Doctor> doctorOpt = doctorRepository.findById(id);
        if (doctorOpt.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        Doctor doctor = doctorOpt.get();
        if (!isDoctorOwner(doctor, authentication)) {
            return forbiddenResponse("You are not authorized to access this dashboard.");
        }

        List<Appointment> appointments = appointmentRepository.findByDoctorId(id);

        long totalAppointments = appointments.size();

        String todayStr = new SimpleDateFormat("EEE MMM dd yyyy", Locale.ENGLISH).format(new Date());
        long todaysAppointments = appointments.stream()
                .filter(a -> todayStr.equals(a.getDate()))
                .count();

        long paidAppointments = appointments.stream()
                .filter(a -> a.getPaymentStatus() == PaymentStatus.PAID)
                .count();

        long unpaidAppointments = appointments.stream()
                .filter(a -> a.getPaymentStatus() == PaymentStatus.UNPAID)
                .count();

        double totalRevenue = paidAppointments * doctor.getFees();

        long patientCount = appointments.stream()
                .map(Appointment::getUserEmail)
                .filter(Objects::nonNull)
                .distinct()
                .count();

        Map<String, Object> stats = new HashMap<>();
        stats.put("appointments", appointments);
        stats.put("totalAppointments", totalAppointments);
        stats.put("todaysAppointments", todaysAppointments);
        stats.put("totalRevenue", totalRevenue);
        stats.put("paidAppointments", paidAppointments);
        stats.put("unpaidAppointments", unpaidAppointments);
        stats.put("patientCount", patientCount);

        return ResponseEntity.ok(stats);
    }

    private boolean isDoctorOwner(Doctor doctor, Authentication authentication) {
        if (authentication == null || authentication.getName() == null || doctor.getEmail() == null) {
            return false;
        }
        return doctor.getEmail().equalsIgnoreCase(authentication.getName());
    }

    private ResponseEntity<Map<String, String>> forbiddenResponse(String message) {
        Map<String, String> body = new LinkedHashMap<>();
        body.put("error", "Forbidden");
        body.put("message", message);
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(body);
    }
}
