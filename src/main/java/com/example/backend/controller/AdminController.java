package com.example.backend.controller;

import com.example.backend.entity.Doctor;
import com.example.backend.entity.Role;
import com.example.backend.entity.Subscription;
import com.example.backend.entity.SubscriptionPlan;
import com.example.backend.repository.AppointmentRepository;
import com.example.backend.repository.DoctorRepository;
import com.example.backend.repository.SubscriptionRepository;
import com.example.backend.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasRole('ADMIN')")
public class AdminController {

    @Autowired
    private DoctorRepository doctorRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AppointmentRepository appointmentRepository;

    @Autowired(required = false)
    private SubscriptionRepository subscriptionRepository;

    @GetMapping("/stats")
    public ResponseEntity<Map<String, Long>> getAdminStats() {
        List<Doctor> doctors = doctorRepository.findAll();
        long totalDoctors = doctors.size();
        long availableDoctors = doctors.stream().filter(Doctor::isAvailable).count();
        long totalPatients = userRepository.findAll().stream()
                .filter(user -> user.getRole() == null || user.getRole() == Role.PATIENT)
                .count();
        long totalAppointments = appointmentRepository.count();

        Map<String, Long> stats = new LinkedHashMap<>();
        stats.put("totalDoctors", totalDoctors);
        stats.put("availableDoctors", availableDoctors);
        stats.put("totalPatients", totalPatients);
        stats.put("totalAppointments", totalAppointments);
        return ResponseEntity.ok(stats);
    }

    @GetMapping("/subscriptions")
    public ResponseEntity<List<Map<String, Object>>> getDoctorSubscriptions() {
        List<Doctor> doctors = doctorRepository.findAll();
        Map<Long, Subscription> subsByDoctorId = subscriptionRepository == null
                ? Map.of()
                : subscriptionRepository.findAll().stream()
                        .filter(s -> s.getDoctor() != null && s.getDoctor().getId() != null)
                        .collect(Collectors.toMap(s -> s.getDoctor().getId(), Function.identity(), (a, b) -> a));

        List<Map<String, Object>> result = doctors.stream().map(doc -> {
            Subscription sub = subsByDoctorId.get(doc.getId());
            SubscriptionPlan plan = (sub != null && sub.getPlan() != null) ? sub.getPlan() : SubscriptionPlan.FREE;
            boolean active = sub == null || sub.isActive();

            Map<String, Object> row = new LinkedHashMap<>();
            row.put("doctorId", doc.getId());
            row.put("doctorName", doc.getName());
            row.put("plan", plan.name());
            row.put("active", active);
            row.put("expiryDate", sub != null ? sub.getExpiryDate() : null);
            return row;
        }).toList();

        return ResponseEntity.ok(result);
    }
}
