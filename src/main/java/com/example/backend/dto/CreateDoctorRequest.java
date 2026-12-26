package com.example.backend.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class CreateDoctorRequest {

    @NotBlank(message = "is required")
    @Size(max = 120, message = "must be 120 characters or fewer")
    private String name;

    @NotBlank(message = "is required")
    @Email(message = "must be a valid email address")
    private String email;

    @NotBlank(message = "is required")
    @Size(min = 6, max = 100, message = "must be between 6 and 100 characters")
    private String password;

    @NotBlank(message = "is required")
    @Size(max = 100, message = "must be 100 characters or fewer")
    private String speciality;

    @NotBlank(message = "is required")
    @Size(max = 50, message = "must be 50 characters or fewer")
    private String experience;

    @NotBlank(message = "is required")
    @Size(max = 100, message = "must be 100 characters or fewer")
    private String degree;

    @DecimalMin(value = "0.0", inclusive = true, message = "must be 0 or greater")
    private double fees;

    @Size(max = 2000, message = "must be 2000 characters or fewer")
    private String about;

    @Size(max = 100, message = "must be 100 characters or fewer")
    private String image;

    private boolean available = true;

    private AddressRequest address;

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }

    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }

    public String getSpeciality() { return speciality; }
    public void setSpeciality(String speciality) { this.speciality = speciality; }

    public String getExperience() { return experience; }
    public void setExperience(String experience) { this.experience = experience; }

    public String getDegree() { return degree; }
    public void setDegree(String degree) { this.degree = degree; }

    public double getFees() { return fees; }
    public void setFees(double fees) { this.fees = fees; }

    public String getAbout() { return about; }
    public void setAbout(String about) { this.about = about; }

    public String getImage() { return image; }
    public void setImage(String image) { this.image = image; }

    public boolean isAvailable() { return available; }
    public void setAvailable(boolean available) { this.available = available; }

    public AddressRequest getAddress() { return address; }
    public void setAddress(AddressRequest address) { this.address = address; }

    public static class AddressRequest {
        @Size(max = 200, message = "must be 200 characters or fewer")
        private String line1;

        @Size(max = 200, message = "must be 200 characters or fewer")
        private String line2;

        public String getLine1() { return line1; }
        public void setLine1(String line1) { this.line1 = line1; }

        public String getLine2() { return line2; }
        public void setLine2(String line2) { this.line2 = line2; }
    }
}
