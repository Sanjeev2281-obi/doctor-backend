package com.example.backend.controller;

import com.example.backend.entity.Appointment;
import com.example.backend.entity.Doctor;
import com.example.backend.entity.Subscription;
import com.example.backend.entity.SubscriptionPlan;
import com.example.backend.repository.AppointmentRepository;
import com.example.backend.repository.DoctorRepository;
import com.example.backend.service.SubscriptionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/api/subscriptions")
public class SubscriptionController {

    @Autowired
    private SubscriptionService subscriptionService;

    @Autowired
    private DoctorRepository doctorRepository;

    @Autowired
    private AppointmentRepository appointmentRepository;

    @GetMapping("/plans")
    public List<Map<String, Object>> getPlans() {
        return Arrays.stream(SubscriptionPlan.values())
                .map(plan -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("plan", plan.name());
                    item.put("monthlyLimit", plan.getMonthlyLimit());
                    item.put("unlimited", plan.getMonthlyLimit() == Integer.MAX_VALUE);
                    item.put("priceInr", plan.getPriceInr());
                    item.put("headline", plan.getHeadline());
                    item.put("description", plan.getDescription());
                    return item;
                })
                .toList();
    }

    @GetMapping("/me")
    @PreAuthorize("hasRole('DOCTOR')")
    public ResponseEntity<?> getMySubscription(Authentication authentication) {
        Optional<Doctor> doctorOpt = doctorRepository.findByEmail(authentication.getName());
        if (doctorOpt.isEmpty()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Map.of("error", "Not Found", "message", "Doctor profile not found."));
        }
        Doctor doctor = doctorOpt.get();
        Subscription sub = subscriptionService.getOrCreateSubscription(doctor);
        return ResponseEntity.ok(toResponse(doctor, sub));
    }

    @PostMapping("/activate")
    @PreAuthorize("hasRole('DOCTOR')")
    public ResponseEntity<?> activateSubscription(
            @RequestBody Map<String, String> body,
            Authentication authentication) {
        Optional<Doctor> doctorOpt = doctorRepository.findByEmail(authentication.getName());
        if (doctorOpt.isEmpty()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Map.of("error", "Not Found", "message", "Doctor profile not found."));
        }
        String rawPlan = body != null ? body.get("plan") : null;
        if (rawPlan == null || rawPlan.isBlank()) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "Bad Request", "message", "Subscription plan is required."));
        }
        SubscriptionPlan plan;
        try {
            plan = SubscriptionPlan.valueOf(rawPlan.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "Bad Request", "message", "Invalid subscription plan. Choose FREE, PRO, or PREMIUM."));
        }

        Doctor doctor = doctorOpt.get();
        Subscription saved = subscriptionService.activatePlan(doctor, plan);
        return ResponseEntity.ok(toResponse(doctor, saved));
    }

    private Map<String, Object> toResponse(Doctor doctor, Subscription sub) {
        SubscriptionPlan effective = subscriptionService.getEffectivePlan(doctor.getId());
        List<Appointment> appointments = appointmentRepository.findByDoctorId(doctor.getId());
        long monthlyUsed = subscriptionService.countMonthlyAppointments(appointments);

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("doctorId", doctor.getId());
        response.put("plan", effective.name());
        response.put("active", sub.isActive());
        response.put("startDate", sub.getStartDate());
        response.put("expiryDate", sub.getExpiryDate());
        response.put("monthlyLimit", effective.getMonthlyLimit());
        response.put("unlimited", effective.getMonthlyLimit() == Integer.MAX_VALUE);
        response.put("monthlyUsed", monthlyUsed);
        response.put("priceInr", effective.getPriceInr());
        return response;
    }
}
