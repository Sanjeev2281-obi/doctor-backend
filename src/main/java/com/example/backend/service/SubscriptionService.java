package com.example.backend.service;

import com.example.backend.entity.*;
import com.example.backend.repository.SubscriptionRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

@Service
public class SubscriptionService {

    @Autowired
    private SubscriptionRepository subscriptionRepository;

    public Subscription getOrCreateSubscription(Doctor doctor) {
        return subscriptionRepository.findByDoctorId(doctor.getId())
                .orElseGet(() -> {
                    Subscription sub = new Subscription();
                    sub.setDoctor(doctor);
                    sub.setPlan(SubscriptionPlan.FREE);
                    sub.setActive(true);
                    sub.setStartDate(LocalDate.now());
                    return subscriptionRepository.save(sub);
                });
    }

    public SubscriptionPlan getEffectivePlan(Long doctorId) {
        if (doctorId == null) {
            return SubscriptionPlan.FREE;
        }
        return subscriptionRepository.findByDoctorId(doctorId)
                .map(sub -> {
                    if (!sub.isActive()) {
                        return SubscriptionPlan.FREE;
                    }
                    if (sub.getExpiryDate() != null && sub.getExpiryDate().isBefore(LocalDate.now())) {
                        return SubscriptionPlan.FREE;
                    }
                    return sub.getPlan() != null ? sub.getPlan() : SubscriptionPlan.FREE;
                })
                .orElse(SubscriptionPlan.FREE);
    }

    public Subscription activatePlan(Doctor doctor, SubscriptionPlan plan) {
        Subscription sub = subscriptionRepository.findByDoctorId(doctor.getId())
                .orElseGet(() -> {
                    Subscription created = new Subscription();
                    created.setDoctor(doctor);
                    return created;
                });

        LocalDate today = LocalDate.now();
        sub.setPlan(plan);
        sub.setActive(true);
        sub.setStartDate(today);
        sub.setExpiryDate(plan == SubscriptionPlan.FREE ? null : today.plusDays(30));
        return subscriptionRepository.save(sub);
    }

    public long countMonthlyAppointments(List<Appointment> doctorAppointments) {
        YearMonth currentMonth = YearMonth.now();
        return doctorAppointments.stream()
                .filter(app -> {
                    AppointmentStatus status = app.getStatus();
                    if (status == AppointmentStatus.CANCELLED || status == AppointmentStatus.REJECTED) {
                        return false;
                    }
                    if (app.getCreatedAt() == null) {
                        return false;
                    }
                    return YearMonth.from(app.getCreatedAt()).equals(currentMonth);
                })
                .count();
    }

    public boolean canAcceptMoreAppointments(Long doctorId, List<Appointment> doctorAppointments) {
        SubscriptionPlan plan = getEffectivePlan(doctorId);
        int limit = plan.getMonthlyLimit();
        if (limit == Integer.MAX_VALUE) {
            return true;
        }
        return countMonthlyAppointments(doctorAppointments) < limit;
    }
}
