package com.example.backend.controller;

import com.example.backend.dto.AiRecommendRequest;
import com.example.backend.dto.AiRecommendResponse;
import com.example.backend.service.AiDoctorRecommendationService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/ai")
public class AiController {

    private final AiDoctorRecommendationService aiDoctorRecommendationService;

    public AiController(AiDoctorRecommendationService aiDoctorRecommendationService) {
        this.aiDoctorRecommendationService = aiDoctorRecommendationService;
    }

    @PostMapping("/recommend")
    public ResponseEntity<AiRecommendResponse> recommendDoctors(@Valid @RequestBody AiRecommendRequest request) {
        AiRecommendResponse response = aiDoctorRecommendationService.recommendDoctors(request.getSymptoms());
        return ResponseEntity.ok(response);
    }
}
