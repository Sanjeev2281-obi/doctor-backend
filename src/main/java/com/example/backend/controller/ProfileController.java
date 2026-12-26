package com.example.backend.controller;

import com.example.backend.entity.Profile;
import com.example.backend.repository.ProfileRepo;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.bind.annotation.GetMapping;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/profile")
public class ProfileController {

    @Autowired
    private ProfileRepo profileRepo;

    @GetMapping("/{email}")
    @PreAuthorize("hasRole('PATIENT')")
    public ResponseEntity<?> getProfile(@PathVariable String email, Authentication authentication) {
        if (email == null || !email.equalsIgnoreCase(authentication.getName())) {
            return forbiddenResponse("You are not authorized to access this profile.");
        }

        String authEmail = authentication.getName();
        Profile profile = profileRepo.findByEmail(authEmail)
                .orElseGet(() -> {
                    Profile p = new Profile();
                    p.setEmail(authEmail);
                    p.setName("");
                    p.setPhone("");
                    p.setGender("Male");
                    profileRepo.save(p);
                    return p;
                });

        return ResponseEntity.ok(profile);
    }

    @PutMapping("/{email}")
    @PreAuthorize("hasRole('PATIENT')")
    public ResponseEntity<?> updateProfile(
            @PathVariable String email,
            @RequestBody Profile updatedProfile,
            Authentication authentication) {
        if (email == null || !email.equalsIgnoreCase(authentication.getName())) {
            return forbiddenResponse("You are not authorized to update this profile.");
        }

        String authEmail = authentication.getName();
        Profile profile = profileRepo.findByEmail(authEmail)
                .orElseGet(() -> {
                    Profile p = new Profile();
                    p.setEmail(authEmail);
                    return p;
                });

        profile.setName(updatedProfile.getName());
        profile.setPhone(updatedProfile.getPhone());
        profile.setGender(updatedProfile.getGender());
        profile.setDob(updatedProfile.getDob());
        profile.setImage(updatedProfile.getImage());
        profile.setAddress(updatedProfile.getAddress());

        profileRepo.save(profile);
        return ResponseEntity.ok(profile);
    }

    private ResponseEntity<Map<String, String>> forbiddenResponse(String message) {
        Map<String, String> body = new LinkedHashMap<>();
        body.put("error", "Forbidden");
        body.put("message", message);
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(body);
    }
}
