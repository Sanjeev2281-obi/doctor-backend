package com.example.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class AiRecommendRequest {

    @NotBlank(message = "must not be empty")
    @Size(max = 1000, message = "must be 1000 characters or fewer")
    private String symptoms;

    public AiRecommendRequest() {
    }

    public AiRecommendRequest(String symptoms) {
        this.symptoms = symptoms;
    }

    public String getSymptoms() {
        return symptoms;
    }

    public void setSymptoms(String symptoms) {
        this.symptoms = symptoms;
    }
}
