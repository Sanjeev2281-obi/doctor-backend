package com.example.backend.service;

import org.springframework.http.HttpStatus;

public class AiRecommendationException extends RuntimeException {

    private final HttpStatus status;

    public AiRecommendationException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus getStatus() {
        return status;
    }
}
