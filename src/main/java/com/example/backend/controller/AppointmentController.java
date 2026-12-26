package com.example.backend.controller;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.bind.annotation.GetMapping;
import com.example.backend.entity.Appointment;
import com.example.backend.entity.AppointmentStatus;
import com.example.backend.entity.Doctor;
import com.example.backend.entity.User;
import com.example.backend.entity.PaymentStatus;
import com.example.backend.repository.AppointmentRepository;
import com.example.backend.repository.DoctorRepository;
import com.example.backend.repository.UserRepository;
import com.example.backend.service.EmailService;
import com.example.backend.service.SubscriptionService;

@RestController
@RequestMapping("/api/appointments")
public class AppointmentController {

    @Autowired
    private AppointmentRepository appointmentRepository;

    @Autowired
    private DoctorRepository doctorRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private EmailService emailService;

    @Autowired(required = false)
    private SubscriptionService subscriptionService;

    private final ConcurrentHashMap<Long, Object> doctorBookingLocks = new ConcurrentHashMap<>();

    @PostMapping
    @PreAuthorize("hasRole('PATIENT')")
    public ResponseEntity<?> createAppointment(
            @RequestBody Appointment appointment,
            Authentication authentication) {
        String authEmail = authentication.getName();
        List<User> patients = userRepository.findByEmail(authEmail);
        if (patients.isEmpty()) {
            return forbiddenResponse("Only registered patients can book appointments.");
        }
        User patient = patients.get(0);

        Doctor doctor = null;
        if (appointment.getDoctor() != null && appointment.getDoctor().getId() != null) {
            doctor = doctorRepository.findById(appointment.getDoctor().getId()).orElse(null);
            if (doctor == null) {
                return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                        .body(Map.of("error", "Bad Request", "message", "Selected doctor not found."));
            }
        }

        if (doctor != null) {
            appointment.setDoctor(doctor);
            appointment.setDoctorName(doctor.getName());
            appointment.setDoctorImage(doctor.getImage());
        }
        appointment.setPatient(patient);
        appointment.setUserEmail(patient.getEmail());

        Appointment saved;
        if (doctor != null && doctor.getId() != null) {
            Object lock = doctorBookingLocks.computeIfAbsent(doctor.getId(), id -> new Object());
            synchronized (lock) {
                boolean alreadyBooked = appointmentRepository.existsByDoctorIdAndDateAndTime(
                        doctor.getId(),
                        appointment.getDate(),
                        appointment.getTime()
                );
                if (alreadyBooked) {
                    return ResponseEntity.status(HttpStatus.CONFLICT)
                            .body("This slot is already booked");
                }

                if (subscriptionService != null) {
                    List<Appointment> doctorAppointments = appointmentRepository.findByDoctorId(doctor.getId());
                    if (!subscriptionService.canAcceptMoreAppointments(doctor.getId(), doctorAppointments)) {
                        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                                .body(Map.of(
                                        "error", "Subscription limit reached",
                                        "message", "This doctor has reached their monthly appointment limit on their current plan."
                                ));
                    }
                }

                appointment.setPaymentStatus(PaymentStatus.UNPAID);
                appointment.setStatus(AppointmentStatus.BOOKED);
                appointment.setCreatedAt(LocalDateTime.now());
                saved = appointmentRepository.save(appointment);
            }
        } else {
            boolean alreadyBooked = appointmentRepository.existsByDoctorNameAndDateAndTime(
                    appointment.getDoctorName(),
                    appointment.getDate(),
                    appointment.getTime()
            );
            if (alreadyBooked) {
                return ResponseEntity.status(HttpStatus.CONFLICT)
                        .body("This slot is already booked");
            }

            appointment.setPaymentStatus(PaymentStatus.UNPAID);
            appointment.setStatus(AppointmentStatus.BOOKED);
            appointment.setCreatedAt(LocalDateTime.now());
            saved = appointmentRepository.save(appointment);
        }

        try {
            emailService.sendAppointmentConfirmation(
                    appointment.getUserEmail(),
                    appointment.getDoctorName(),
                    appointment.getDate(),
                    appointment.getTime()
            );
        } catch (Exception e) {
            System.err.println("Email sending failed: " + e.getMessage());
        }

        return ResponseEntity.ok(saved);
    }

    @PutMapping("/pay/{id}")
    @PreAuthorize("hasRole('PATIENT')")
    public ResponseEntity<?> payAppointment(@PathVariable Long id, Authentication authentication) {
        Optional<Appointment> appointmentOpt = appointmentRepository.findById(id);
        if (appointmentOpt.isEmpty()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body("Appointment not found");
        }

        Appointment appointment = appointmentOpt.get();
        if (!isOwnedByPatient(appointment, authentication.getName())) {
            return forbiddenResponse("You are not authorized to pay for this appointment.");
        }

        appointment.setPaymentStatus(PaymentStatus.PAID);
        appointmentRepository.save(appointment);

        return ResponseEntity.ok("Payment successful");
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('PATIENT', 'DOCTOR')")
    public ResponseEntity<List<Appointment>> getOwnAppointments(Authentication authentication) {
        String authEmail = authentication.getName();
        boolean isDoctor = hasAuthority(authentication, "ROLE_DOCTOR");
        if (isDoctor) {
            Optional<Doctor> doctorOpt = doctorRepository.findByEmail(authEmail);
            return doctorOpt
                    .map(doc -> ResponseEntity.ok(appointmentRepository.findByDoctorId(doc.getId())))
                    .orElseGet(() -> ResponseEntity.ok(List.of()));
        }
        return ResponseEntity.ok(appointmentRepository.findByUserEmail(authEmail));
    }

    @GetMapping("/{email}")
    @PreAuthorize("hasRole('PATIENT')")
    public ResponseEntity<?> getAppointmentsByUser(@PathVariable String email, Authentication authentication) {
        if (email == null || !email.equalsIgnoreCase(authentication.getName())) {
            return forbiddenResponse("You are not authorized to access these appointments.");
        }
        return ResponseEntity.ok(appointmentRepository.findByUserEmail(authentication.getName()));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('PATIENT', 'DOCTOR')")
    public ResponseEntity<?> deleteAppointment(@PathVariable Long id, Authentication authentication) {
        Optional<Appointment> appointmentOpt = appointmentRepository.findById(id);
        if (appointmentOpt.isEmpty()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body("Appointment not found");
        }

        Appointment appointment = appointmentOpt.get();
        String authEmail = authentication.getName();
        boolean allowed = hasAuthority(authentication, "ROLE_DOCTOR")
                ? isOwnedByDoctor(appointment, authEmail)
                : isOwnedByPatient(appointment, authEmail);

        if (!allowed) {
            return forbiddenResponse("You are not authorized to cancel this appointment.");
        }

        appointmentRepository.deleteById(id);
        return ResponseEntity.ok("Appointment cancelled!");
    }

    @PutMapping("/{id}/status")
    @PreAuthorize("hasRole('DOCTOR')")
    public ResponseEntity<?> updateAppointmentStatus(
            @PathVariable Long id,
            @RequestBody Map<String, String> body,
            Authentication authentication) {
        Optional<Appointment> appointmentOpt = appointmentRepository.findById(id);
        if (appointmentOpt.isEmpty()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Map.of("error", "Not Found", "message", "Appointment not found."));
        }

        Appointment appointment = appointmentOpt.get();
        if (!isOwnedByDoctor(appointment, authentication.getName())) {
            return forbiddenResponse("You are not authorized to update this appointment.");
        }

        String requested = body != null ? body.get("status") : null;
        if (requested == null || requested.isBlank()) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "Bad Request", "message", "Status is required."));
        }

        AppointmentStatus nextStatus;
        try {
            nextStatus = AppointmentStatus.valueOf(requested.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "Bad Request", "message", "Invalid appointment status."));
        }

        AppointmentStatus currentStatus = appointment.getStatus();
        if (!isValidDoctorTransition(currentStatus, nextStatus)) {
            return ResponseEntity.badRequest()
                    .body(Map.of(
                            "error", "Invalid status transition",
                            "message", "Cannot transition appointment from " + currentStatus + " to " + nextStatus + "."
                    ));
        }

        appointment.setStatus(nextStatus);
        Appointment saved = appointmentRepository.save(appointment);
        return ResponseEntity.ok(saved);
    }

    private boolean isValidDoctorTransition(AppointmentStatus current, AppointmentStatus next) {
        if (current == AppointmentStatus.BOOKED) {
            return next == AppointmentStatus.CONFIRMED || next == AppointmentStatus.REJECTED;
        }
        if (current == AppointmentStatus.CONFIRMED) {
            return next == AppointmentStatus.COMPLETED;
        }
        return false;
    }

    private boolean isOwnedByPatient(Appointment appointment, String authEmail) {
        if (authEmail == null) {
            return false;
        }
        if (appointment.getPatient() != null && appointment.getPatient().getEmail() != null) {
            return appointment.getPatient().getEmail().equalsIgnoreCase(authEmail);
        }
        return appointment.getUserEmail() != null && appointment.getUserEmail().equalsIgnoreCase(authEmail);
    }

    private boolean isOwnedByDoctor(Appointment appointment, String authEmail) {
        if (authEmail == null || appointment.getDoctor() == null || appointment.getDoctor().getEmail() == null) {
            return false;
        }
        return appointment.getDoctor().getEmail().equalsIgnoreCase(authEmail);
    }

    private boolean hasAuthority(Authentication authentication, String authority) {
        return authentication.getAuthorities().stream()
                .anyMatch(a -> authority.equals(a.getAuthority()));
    }

    private ResponseEntity<Map<String, String>> forbiddenResponse(String message) {
        Map<String, String> body = new LinkedHashMap<>();
        body.put("error", "Forbidden");
        body.put("message", message);
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(body);
    }
}
