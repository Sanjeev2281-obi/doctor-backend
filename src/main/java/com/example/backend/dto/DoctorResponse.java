package com.example.backend.dto;

import com.example.backend.entity.Doctor;
import com.example.backend.entity.Role;

public class DoctorResponse {
    private Long id;
    private String name;
    private String email;
    private String speciality;
    private String experience;
    private double fees;
    private String degree;
    private String about;
    private String image;
    private boolean available;
    private String role;
    private AddressResponse address;

    public static DoctorResponse from(Doctor doctor) {
        DoctorResponse response = new DoctorResponse();
        response.setId(doctor.getId());
        response.setName(doctor.getName());
        response.setEmail(doctor.getEmail());
        response.setSpeciality(doctor.getSpeciality());
        response.setExperience(doctor.getExperience());
        response.setFees(doctor.getFees());
        response.setDegree(doctor.getDegree());
        response.setAbout(doctor.getAbout());
        response.setImage(doctor.getImage());
        response.setAvailable(doctor.isAvailable());
        Role role = doctor.getRole() != null ? doctor.getRole() : Role.DOCTOR;
        response.setRole(role.name());
        if (doctor.getAddress() != null) {
            AddressResponse address = new AddressResponse();
            address.setLine1(doctor.getAddress().getLine1());
            address.setLine2(doctor.getAddress().getLine2());
            response.setAddress(address);
        }
        return response;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }

    public String getSpeciality() { return speciality; }
    public void setSpeciality(String speciality) { this.speciality = speciality; }

    public String getExperience() { return experience; }
    public void setExperience(String experience) { this.experience = experience; }

    public double getFees() { return fees; }
    public void setFees(double fees) { this.fees = fees; }

    public String getDegree() { return degree; }
    public void setDegree(String degree) { this.degree = degree; }

    public String getAbout() { return about; }
    public void setAbout(String about) { this.about = about; }

    public String getImage() { return image; }
    public void setImage(String image) { this.image = image; }

    public boolean isAvailable() { return available; }
    public void setAvailable(boolean available) { this.available = available; }

    public String getRole() { return role; }
    public void setRole(String role) { this.role = role; }

    public AddressResponse getAddress() { return address; }
    public void setAddress(AddressResponse address) { this.address = address; }

    public static class AddressResponse {
        private String line1;
        private String line2;

        public String getLine1() { return line1; }
        public void setLine1(String line1) { this.line1 = line1; }
        public String getLine2() { return line2; }
        public void setLine2(String line2) { this.line2 = line2; }
    }
}
