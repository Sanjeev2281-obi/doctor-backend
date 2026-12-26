package com.example.backend.controller;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;
import jakarta.validation.Valid;
import com.example.backend.dto.LoginRequest;
import com.example.backend.dto.SignupRequest;
import com.example.backend.entity.User;
import com.example.backend.entity.Doctor;
import com.example.backend.entity.Role;
import com.example.backend.repository.UserRepository;
import com.example.backend.repository.DoctorRepository;
import com.example.backend.security.JwtUtil;
import com.example.backend.security.PasswordUtils;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private DoctorRepository doctorRepository;

    @Autowired
    private JwtUtil jwtUtil;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @PostMapping("/signup")
    public ResponseEntity<?> signup(@Valid @RequestBody SignupRequest request) {
        try {
            String normalizedEmail = request.getEmail().trim();
            List<User> existingUsers = userRepository.findByEmail(normalizedEmail);
            Optional<Doctor> existingDoctor = doctorRepository.findByEmail(normalizedEmail);
            if (!existingUsers.isEmpty() || existingDoctor.isPresent()) {
                return ResponseEntity.status(HttpStatus.CONFLICT)
                        .body(Map.of(
                                "error", "Email already registered",
                                "message", "An account already exists with this email."
                        ));
            }

            User user = new User();
            user.setName(request.getName().trim());
            user.setEmail(normalizedEmail);
            user.setPassword(passwordEncoder.encode(request.getPassword()));
            user.setRole(Role.PATIENT);
            User saved = userRepository.save(user);

            return ResponseEntity.ok(new UserResponse(
                    saved.getId(),
                    saved.getName(),
                    saved.getEmail(),
                    saved.getRole().name()
            ));
        } catch (Exception e) {
            return ResponseEntity.status(500).body(Map.of(
                    "error", "Signup error",
                    "message", "Something went wrong. Please try again."
            ));
        }
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@Valid @RequestBody LoginRequest credentials) {
        try {
            List<User> existingUsers = userRepository.findByEmail(credentials.getEmail());
            if (!existingUsers.isEmpty()) {
                User existing = existingUsers.get(0);
                if (!passwordMatches(credentials.getPassword(), existing.getPassword())) {
                    return ResponseEntity.status(401).body("Invalid credentials");
                }
                upgradePasswordIfLegacy(existing, credentials.getPassword());

                String token = jwtUtil.generateToken(existing.getEmail());
                Role role = existing.getRole() != null ? existing.getRole() : Role.PATIENT;

                UserResponse userResponse = new UserResponse(
                    existing.getId(),
                    existing.getName(),
                    existing.getEmail(),
                    role.name()
                );
                return ResponseEntity.ok(new LoginResponse(token, userResponse));
            }

            Optional<Doctor> existingDoctorOpt = doctorRepository.findByEmail(credentials.getEmail());
            if (existingDoctorOpt.isPresent()) {
                Doctor existingDoctor = existingDoctorOpt.get();
                if (!passwordMatches(credentials.getPassword(), existingDoctor.getPassword())) {
                    return ResponseEntity.status(401).body("Invalid credentials");
                }
                upgradeDoctorPasswordIfLegacy(existingDoctor, credentials.getPassword());

                String token = jwtUtil.generateToken(existingDoctor.getEmail());
                Role role = existingDoctor.getRole() != null ? existingDoctor.getRole() : Role.DOCTOR;

                UserResponse userResponse = new UserResponse(
                    existingDoctor.getId(),
                    existingDoctor.getName(),
                    existingDoctor.getEmail(),
                    role.name()
                );
                return ResponseEntity.ok(new LoginResponse(token, userResponse));
            }

            return ResponseEntity.status(401).body("Invalid credentials");
        } catch (Exception e) {
            return ResponseEntity.status(500).body("Login error");
        }
    }

    private boolean passwordMatches(String rawPassword, String storedPassword) {
        if (rawPassword == null || storedPassword == null) {
            return false;
        }
        if (PasswordUtils.isBcryptHash(storedPassword)) {
            return passwordEncoder.matches(rawPassword, storedPassword);
        }
        return storedPassword.equals(rawPassword);
    }

    private void upgradePasswordIfLegacy(User user, String rawPassword) {
        if (!PasswordUtils.isBcryptHash(user.getPassword())) {
            user.setPassword(passwordEncoder.encode(rawPassword));
            userRepository.save(user);
        }
    }

    private void upgradeDoctorPasswordIfLegacy(Doctor doctor, String rawPassword) {
        if (!PasswordUtils.isBcryptHash(doctor.getPassword())) {
            doctor.setPassword(passwordEncoder.encode(rawPassword));
            doctorRepository.save(doctor);
        }
    }

    public static class LoginResponse {
        private String token;
        private UserResponse user;

        public LoginResponse(String token, UserResponse user) {
            this.token = token;
            this.user = user;
        }

        public String getToken() { return token; }
        public void setToken(String token) { this.token = token; }

        public UserResponse getUser() { return user; }
        public void setUser(UserResponse user) { this.user = user; }
    }

    public static class UserResponse {
        private Long id;
        private String name;
        private String email;
        private String role;

        public UserResponse(Long id, String name, String email, String role) {
            this.id = id;
            this.name = name;
            this.email = email;
            this.role = role;
        }

        public Long getId() { return id; }
        public void setId(Long id) { this.id = id; }

        public String getName() { return name; }
        public void setName(String name) { this.name = name; }

        public String getEmail() { return email; }
        public void setEmail(String email) { this.email = email; }

        public String getRole() { return role; }
        public void setRole(String role) { this.role = role; }
    }
}
