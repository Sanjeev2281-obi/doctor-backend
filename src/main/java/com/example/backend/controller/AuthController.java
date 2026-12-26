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
import com.example.backend.dto.CreateDoctorRequest;
import com.example.backend.dto.DoctorResponse;
import com.example.backend.dto.LoginRequest;
import com.example.backend.dto.SignupRequest;
import com.example.backend.entity.User;
import com.example.backend.entity.Doctor;
import com.example.backend.entity.Role;
import com.example.backend.repository.UserRepository;
import com.example.backend.repository.DoctorRepository;
import com.example.backend.security.JwtUtil;
import com.example.backend.security.PasswordUtils;
import com.example.backend.service.SubscriptionService;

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

    @Autowired(required = false)
    private SubscriptionService subscriptionService;

    @PostMapping("/register-doctor")
    public ResponseEntity<?> registerDoctor(@Valid @RequestBody CreateDoctorRequest request) {
        String normalizedEmail = request.getEmail().trim();
        if (!userRepository.findByEmail(normalizedEmail).isEmpty()
                || doctorRepository.findByEmail(normalizedEmail).isPresent()) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(Map.of(
                            "error", "Email already registered",
                            "message", "An account already exists with this email."
                    ));
        }

        Doctor doctor = new Doctor();
        doctor.setName(request.getName().trim());
        doctor.setEmail(normalizedEmail);
        doctor.setPassword(passwordEncoder.encode(request.getPassword()));
        doctor.setSpeciality(request.getSpeciality().trim());
        doctor.setExperience(request.getExperience().trim());
        doctor.setDegree(request.getDegree().trim());
        doctor.setFees(request.getFees());
        doctor.setAbout(request.getAbout() != null ? request.getAbout().trim() : "");
        doctor.setImage(request.getImage() != null && !request.getImage().isBlank() ? request.getImage().trim() : "doc1");
        doctor.setAvailable(request.isAvailable());
        doctor.setRole(Role.DOCTOR);
        if (request.getAddress() != null) {
            doctor.setAddress(new Doctor.Address(
                    request.getAddress().getLine1() != null ? request.getAddress().getLine1().trim() : "",
                    request.getAddress().getLine2() != null ? request.getAddress().getLine2().trim() : ""
            ));
        }

        Doctor saved = doctorRepository.save(doctor);
        if (subscriptionService != null) {
            subscriptionService.getOrCreateSubscription(saved);
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(DoctorResponse.from(saved));
    }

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
        Role requestedRole;
        try {
            requestedRole = Role.valueOf(credentials.getRole().trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(Map.of(
                    "error", "Invalid role",
                    "message", "Login role must be PATIENT, DOCTOR, or ADMIN."
            ));
        }

        try {
            String normalizedEmail = credentials.getEmail().trim();
            List<User> existingUsers = userRepository.findByEmail(normalizedEmail);
            Optional<Doctor> existingDoctorOpt = doctorRepository.findByEmail(normalizedEmail);

            if (!existingUsers.isEmpty()) {
                User existing = existingUsers.get(0);
                if (!passwordMatches(credentials.getPassword(), existing.getPassword())) {
                    return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of(
                            "error", "Unauthorized",
                            "message", "Invalid credentials"
                    ));
                }
                upgradePasswordIfLegacy(existing, credentials.getPassword());

                Role actualRole = existing.getRole() != null ? existing.getRole() : Role.PATIENT;
                if (actualRole != requestedRole) {
                    return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of(
                            "error", "Role mismatch",
                            "message", "Invalid login role. This account is registered as a " + actualRole.name() + "."
                    ));
                }

                String token = jwtUtil.generateToken(existing.getEmail());
                return ResponseEntity.ok(new LoginResponse(
                        token,
                        new UserResponse(existing.getId(), existing.getName(), existing.getEmail(), actualRole.name())
                ));
            }

            if (existingDoctorOpt.isPresent()) {
                Doctor existingDoctor = existingDoctorOpt.get();
                if (!passwordMatches(credentials.getPassword(), existingDoctor.getPassword())) {
                    return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of(
                            "error", "Unauthorized",
                            "message", "Invalid credentials"
                    ));
                }
                upgradeDoctorPasswordIfLegacy(existingDoctor, credentials.getPassword());

                Role actualRole = existingDoctor.getRole() != null ? existingDoctor.getRole() : Role.DOCTOR;
                if (actualRole != requestedRole) {
                    return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of(
                            "error", "Role mismatch",
                            "message", "Invalid login role. This account is registered as a " + actualRole.name() + "."
                    ));
                }

                String token = jwtUtil.generateToken(existingDoctor.getEmail());
                return ResponseEntity.ok(new LoginResponse(
                        token,
                        new UserResponse(existingDoctor.getId(), existingDoctor.getName(), existingDoctor.getEmail(), actualRole.name())
                ));
            }

            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of(
                    "error", "Unauthorized",
                    "message", "Invalid credentials"
            ));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(Map.of(
                    "error", "Login error",
                    "message", "Login error"
            ));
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
