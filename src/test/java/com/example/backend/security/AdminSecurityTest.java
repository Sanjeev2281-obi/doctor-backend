package com.example.backend.security;

import com.example.backend.SecurityConfig;
import com.example.backend.controller.AdminController;
import com.example.backend.controller.ApiExceptionHandler;
import com.example.backend.controller.AuthController;
import com.example.backend.controller.DoctorController;
import com.example.backend.entity.Doctor;
import com.example.backend.entity.Role;
import com.example.backend.entity.User;
import com.example.backend.repository.AppointmentRepository;
import com.example.backend.repository.DoctorRepository;
import com.example.backend.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestExecutionListeners;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.support.DependencyInjectionTestExecutionListener;
import org.springframework.test.web.servlet.MockMvc;

import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({
        DoctorController.class,
        AdminController.class,
        AuthController.class
})
@Import({
        SecurityConfig.class,
        ApiExceptionHandler.class,
        JwtAuthenticationEntryPoint.class,
        JwtFilter.class,
        JwtUtil.class,
        AuthService.class,
        AdminSecurityTest.AdminTestBeans.class
})
@TestPropertySource(properties = "jwt.secret=test-only-jwt-secret-key-32-chars-min")
@TestExecutionListeners(
        listeners = DependencyInjectionTestExecutionListener.class,
        mergeMode = TestExecutionListeners.MergeMode.REPLACE_DEFAULTS
)
class AdminSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtUtil jwtUtil;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private String adminToken;
    private String doctorToken;
    private String patientToken;

    @BeforeEach
    void setUp() {
        AdminTestBeans.LAST_SAVED_DOCTOR.set(null);
        adminToken = jwtUtil.generateToken("admin@clinic.com");
        doctorToken = jwtUtil.generateToken("doctorA@gmail.com");
        patientToken = jwtUtil.generateToken("patientA@gmail.com");
    }

    @TestConfiguration
    static class AdminTestBeans {
        static final AtomicReference<Doctor> LAST_SAVED_DOCTOR = new AtomicReference<>();
        private static final PasswordEncoder ENCODER = new BCryptPasswordEncoder();
        private static final String HASHED_PASS = ENCODER.encode("secret123");

        private static User adminUser() {
            User u = new User();
            u.setId(1L);
            u.setName("Admin");
            u.setEmail("admin@clinic.com");
            u.setPassword(HASHED_PASS);
            u.setRole(Role.ADMIN);
            return u;
        }

        private static User patientUser() {
            User u = new User();
            u.setId(2L);
            u.setName("Patient A");
            u.setEmail("patientA@gmail.com");
            u.setPassword(HASHED_PASS);
            u.setRole(Role.PATIENT);
            return u;
        }

        private static Doctor doctorA() {
            Doctor d = new Doctor();
            d.setId(7L);
            d.setName("Doctor A");
            d.setEmail("doctorA@gmail.com");
            d.setPassword(HASHED_PASS);
            d.setSpeciality("General physician");
            d.setExperience("5 Years");
            d.setDegree("MBBS");
            d.setFees(500.0);
            d.setAvailable(true);
            d.setRole(Role.DOCTOR);
            return d;
        }

        @Bean
        UserRepository userRepository() {
            return (UserRepository) Proxy.newProxyInstance(
                    UserRepository.class.getClassLoader(),
                    new Class[]{UserRepository.class},
                    (proxy, method, args) -> switch (method.getName()) {
                        case "toString" -> "AdminTestUserRepository";
                        case "hashCode" -> System.identityHashCode(proxy);
                        case "equals" -> proxy == args[0];
                        case "findAll" -> List.of(adminUser(), patientUser());
                        case "findByEmail" -> {
                            String email = (String) args[0];
                            if ("admin@clinic.com".equalsIgnoreCase(email)) yield List.of(adminUser());
                            if ("patientA@gmail.com".equalsIgnoreCase(email)) yield List.of(patientUser());
                            yield List.of();
                        }
                        case "save" -> args[0];
                        default -> List.of();
                    }
            );
        }

        @Bean
        DoctorRepository doctorRepository() {
            return (DoctorRepository) Proxy.newProxyInstance(
                    DoctorRepository.class.getClassLoader(),
                    new Class[]{DoctorRepository.class},
                    (proxy, method, args) -> switch (method.getName()) {
                        case "toString" -> "AdminTestDoctorRepository";
                        case "hashCode" -> System.identityHashCode(proxy);
                        case "equals" -> proxy == args[0];
                        case "findAll" -> List.of(doctorA());
                        case "count" -> 1L;
                        case "findByEmail" -> {
                            String email = (String) args[0];
                            if ("doctorA@gmail.com".equalsIgnoreCase(email)) yield Optional.of(doctorA());
                            yield Optional.empty();
                        }
                        case "save" -> {
                            Doctor saved = (Doctor) args[0];
                            if (saved.getId() == null) {
                                saved.setId(99L);
                            }
                            LAST_SAVED_DOCTOR.set(saved);
                            yield saved;
                        }
                        default -> List.of();
                    }
            );
        }

        @Bean
        AppointmentRepository appointmentRepository() {
            return (AppointmentRepository) Proxy.newProxyInstance(
                    AppointmentRepository.class.getClassLoader(),
                    new Class[]{AppointmentRepository.class},
                    (proxy, method, args) -> switch (method.getName()) {
                        case "toString" -> "AdminTestAppointmentRepository";
                        case "hashCode" -> System.identityHashCode(proxy);
                        case "equals" -> proxy == args[0];
                        case "count" -> 4L;
                        default -> List.of();
                    }
            );
        }
    }

    @Test
    void admin_canCreateDoctor_hashesPassword_andOmitsPasswordInResponse() throws Exception {
        String body = """
                {
                  "name": "Dr. John Smith",
                  "email": "john@example.com",
                  "password": "temporary-password",
                  "speciality": "General physician",
                  "experience": "8 Years",
                  "fees": 500,
                  "degree": "MBBS",
                  "about": "Experienced general physician",
                  "image": "doc2",
                  "available": true,
                  "address": { "line1": "Chennai", "line2": "TN" }
                }
                """;

        mockMvc.perform(post("/api/doctors")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(99))
                .andExpect(jsonPath("$.name").value("Dr. John Smith"))
                .andExpect(jsonPath("$.email").value("john@example.com"))
                .andExpect(jsonPath("$.role").value("DOCTOR"))
                .andExpect(jsonPath("$.password").doesNotExist());

        Doctor saved = AdminTestBeans.LAST_SAVED_DOCTOR.get();
        assertNotNull(saved);
        assertNotEquals("temporary-password", saved.getPassword());
        assertTrue(passwordEncoder.matches("temporary-password", saved.getPassword()));
    }

    @Test
    void createDoctor_rejectsPatientDoctorAndUnauthenticated() throws Exception {
        String body = """
                {
                  "name": "Dr. Test",
                  "email": "newdoc@example.com",
                  "password": "password123",
                  "speciality": "Dermatologist",
                  "experience": "2 Years",
                  "fees": 400,
                  "degree": "MBBS",
                  "available": true
                }
                """;

        mockMvc.perform(post("/api/doctors")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/doctors")
                        .header("Authorization", "Bearer " + patientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/doctors")
                        .header("Authorization", "Bearer " + doctorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isForbidden());
    }

    @Test
    void createDoctor_rejectsDuplicateEmailsAcrossAllRoles() throws Exception {
        String template = """
                {
                  "name": "Dr. Dup",
                  "email": "%s",
                  "password": "password123",
                  "speciality": "Neurologist",
                  "experience": "4 Years",
                  "fees": 500,
                  "degree": "MBBS",
                  "available": true
                }
                """;

        mockMvc.perform(post("/api/doctors")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(template.formatted("patientA@gmail.com")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("An account already exists with this email."));

        mockMvc.perform(post("/api/doctors")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(template.formatted("doctorA@gmail.com")))
                .andExpect(status().isConflict());

        mockMvc.perform(post("/api/doctors")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(template.formatted("admin@clinic.com")))
                .andExpect(status().isConflict());
    }

    @Test
    void adminLogin_returnsAdminRole_andAdminStatsAreProtected() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"admin@clinic.com\",\"password\":\"secret123\",\"role\":\"ADMIN\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.role").value("ADMIN"))
                .andExpect(jsonPath("$.token").isNotEmpty());

        mockMvc.perform(get("/api/admin/stats")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalDoctors").value(1))
                .andExpect(jsonPath("$.totalPatients").value(1))
                .andExpect(jsonPath("$.totalAppointments").value(4));

        mockMvc.perform(get("/api/admin/stats")
                        .header("Authorization", "Bearer " + doctorToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/admin/stats")
                        .header("Authorization", "Bearer " + patientToken))
                .andExpect(status().isForbidden());
    }
}
