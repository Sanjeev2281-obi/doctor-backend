package com.example.backend.dto;

import java.util.List;

public class AiRecommendResponse {

    private String speciality;
    private String note;
    private String disclaimer;
    private List<RecommendedDoctor> recommendations;

    public AiRecommendResponse() {
    }

    public AiRecommendResponse(String speciality, String note, String disclaimer, List<RecommendedDoctor> recommendations) {
        this.speciality = speciality;
        this.note = note;
        this.disclaimer = disclaimer;
        this.recommendations = recommendations;
    }

    public String getSpeciality() {
        return speciality;
    }

    public void setSpeciality(String speciality) {
        this.speciality = speciality;
    }

    public String getNote() {
        return note;
    }

    public void setNote(String note) {
        this.note = note;
    }

    public String getDisclaimer() {
        return disclaimer;
    }

    public void setDisclaimer(String disclaimer) {
        this.disclaimer = disclaimer;
    }

    public List<RecommendedDoctor> getRecommendations() {
        return recommendations;
    }

    public void setRecommendations(List<RecommendedDoctor> recommendations) {
        this.recommendations = recommendations;
    }

    public static class RecommendedDoctor {
        private DoctorResponse doctor;
        private String reason;

        public RecommendedDoctor() {
        }

        public RecommendedDoctor(DoctorResponse doctor, String reason) {
            this.doctor = doctor;
            this.reason = reason;
        }

        public DoctorResponse getDoctor() {
            return doctor;
        }

        public void setDoctor(DoctorResponse doctor) {
            this.doctor = doctor;
        }

        public String getReason() {
            return reason;
        }

        public void setReason(String reason) {
            this.reason = reason;
        }
    }
}
