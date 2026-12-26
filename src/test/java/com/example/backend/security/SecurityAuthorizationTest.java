package com.example.backend.security;

import com.example.backend.SecurityConfig;
import com.example.backend.controller.*;
import com.example.backend.entity.*;
import com.example.backend.repository.AppointmentRepository;
import com.example.backend.repository.DoctorRepository;
import com.example.backend.repository.ProfileRepo;
import com.example.backend.repository.UserRepository;
import com.example.backend.service.EmailService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestExecutionListeners;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.support.DependencyInjectionTestExecutionListener;
import org.springframework.test.web.servlet.MockMvc;

import java.lang.reflect.Proxy;
import java.util.*;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest({
        DoctorController.class,
        AppointmentController.class,
        ProfileController.class,
        AuthController.class
})
@Import({
        SecurityConfig.class,
        ApiExceptionHandler.class,
        JwtAuthenticationEntryPoint.class,
        JwtFilter.class,
        JwtUtil.class,
        AuthService.class,
        SecurityAuthorizationTest.TestBeans.class
})
@TestPropertySource(properties = "jwt.secret=test-only-jwt-secret-key-32-chars-min")
@TestExecutionListeners(
        listeners = DependencyInjectionTestExecutionListener.class,
        mergeMode = TestExecutionListeners.MergeMode.REPLACE_DEFAULTS
)
class SecurityAuthorizationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtUtil jwtUtil;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private String doctorAToken;
    private String doctorBToken;
    private String patientAToken;
    private String patientBToken;

    @BeforeEach
    void setUpTokens() {
        doctorAToken = jwtUtil.generateToken("doctorA@gmail.com");
        doctorBToken = jwtUtil.generateToken("doctorB@gmail.com");
        patientAToken = jwtUtil.generateToken("patientA@gmail.com");
        patientBToken = jwtUtil.generateToken("patientB@gmail.com");
    }

    @TestConfiguration
    static class TestBeans {
        private Doctor doctorA() {
            Doctor d = new Doctor();
            d.setId(7L);
            d.setName("Doctor A");
            d.setEmail("doctorA@gmail.com");
            d.setPassword("$2a$10$7EqJtq98hPqEX7fNZaFWoO5rN3wX0X9v1J7n6J5H4G3F2E1D0C9B8");
            d.setSpeciality("General physician");
            d.setExperience("5 Years");
            d.setFees(50.0);
            d.setAvailable(true);
            d.setRole(Role.DOCTOR);
            return d;
        }

        private Doctor doctorB() {
            Doctor d = new Doctor();
            d.setId(8L);
            d.setName("Doctor B");
            d.setEmail("doctorB@gmail.com");
            d.setPassword("$2a$10$7EqJtq98hPqEX7fNZaFWoO5rN3wX0X9v1J7n6J5H4G3F2E1D0C9B8");
            d.setSpeciality("Dermatologist");
            d.setExperience("3 Years");
            d.setFees(60.0);
            d.setAvailable(true);
            d.setRole(Role.DOCTOR);
            return d;
        }

        private User patientA() {
            User u = new User();
            u.setId(101L);
            u.setName("Patient A");
            u.setEmail("patientA@gmail.com");
            u.setPassword("$2a$10$7EqJtq98hPqEX7fNZaFWoO5rN3wX0X9v1J7n6J5H4G3F2E1D0C9B8");
            u.setRole(Role.PATIENT);
            return u;
        }

        private User patientB() {
            User u = new User();
            u.setId(102L);
            u.setName("Patient B");
            u.setEmail("patientB@gmail.com");
            u.setPassword("$2a$10$7EqJtq98hPqEX7fNZaFWoO5rN3wX0X9v1J7n6J5H4G3F2E1D0C9B8");
            u.setRole(Role.PATIENT);
            return u;
        }

        private Appointment appointmentOfPatientBWithDoctorB() {
            Appointment a = new Appointment();
            a.setId(500L);
            a.setPatient(patientB());
            a.setUserEmail("patientB@gmail.com");
            a.setDoctor(doctorB());
            a.setDoctorName("Doctor B");
            a.setDate("Mon Dec 28 2026");
            a.setTime("10:00 AM");
            a.setPaymentStatus(PaymentStatus.UNPAID);
            return a;
        }

        @Bean
        DoctorRepository doctorRepository() {
            return (DoctorRepository) Proxy.newProxyInstance(
                    DoctorRepository.class.getClassLoader(),
                    new Class[]{DoctorRepository.class},
                    (proxy, method, args) -> switch (method.getName()) {
                        case "toString" -> "TestDoctorRepository";
                        case "hashCode" -> System.identityHashCode(proxy);
                        case "equals" -> proxy == args[0];
                        case "findAll" -> List.of(doctorA(), doctorB());
                        case "count" -> 10L;
                        case "findById" -> {
                            Long id = (Long) args[0];
                            if (Long.valueOf(7L).equals(id)) yield Optional.of(doctorA());
                            if (Long.valueOf(8L).equals(id)) yield Optional.of(doctorB());
                            yield Optional.empty();
                        }
                        case "findByEmail" -> {
                            String email = (String) args[0];
                            if ("doctorA@gmail.com".equalsIgnoreCase(email)) yield Optional.of(doctorA());
                            if ("doctorB@gmail.com".equalsIgnoreCase(email)) yield Optional.of(doctorB());
                            if ("doctor@gmail.com".equalsIgnoreCase(email)) yield Optional.of(doctorA());
                            yield Optional.empty();
                        }
                        case "save" -> args[0];
                        default -> List.of();
                    }
            );
        }

        @Bean
        UserRepository userRepository() {
            return (UserRepository) Proxy.newProxyInstance(
                    UserRepository.class.getClassLoader(),
                    new Class[]{UserRepository.class},
                    (proxy, method, args) -> switch (method.getName()) {
                        case "toString" -> "TestUserRepository";
                        case "hashCode" -> System.identityHashCode(proxy);
                        case "equals" -> proxy == args[0];
                        case "findByEmail" -> {
                            String email = (String) args[0];
                            if ("patientA@gmail.com".equalsIgnoreCase(email)) yield List.of(patientA());
                            if ("patientB@gmail.com".equalsIgnoreCase(email)) yield List.of(patientB());
                            yield List.of();
                        }
                        case "findById" -> {
                            Long id = (Long) args[0];
                            if (Long.valueOf(101L).equals(id)) yield Optional.of(patientA());
                            if (Long.valueOf(102L).equals(id)) yield Optional.of(patientB());
                            yield Optional.empty();
                        }
                        case "save" -> args[0];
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
                        case "toString" -> "TestAppointmentRepository";
                        case "hashCode" -> System.identityHashCode(proxy);
                        case "equals" -> proxy == args[0];
                        case "findById" -> {
                            Long id = (Long) args[0];
                            if (Long.valueOf(500L).equals(id)) yield Optional.of(appointmentOfPatientBWithDoctorB());
                            yield Optional.empty();
                        }
                        case "findByDoctorId" -> {
                            Long id = (Long) args[0];
                            if (Long.valueOf(8L).equals(id)) yield List.of(appointmentOfPatientBWithDoctorB());
                            yield List.of();
                        }
                        case "findByUserEmail" -> {
                            String email = (String) args[0];
                            if ("patientB@gmail.com".equalsIgnoreCase(email)) yield List.of(appointmentOfPatientBWithDoctorB());
                            yield List.of();
                        }
                        case "existsByDoctorIdAndDateAndTime", "existsByDoctorNameAndDateAndTime" -> false;
                        case "save" -> args[0];
                        default -> null;
                    }
            );
        }

        @Bean
        ProfileRepo profileRepo() {
            return (ProfileRepo) Proxy.newProxyInstance(
                    ProfileRepo.class.getClassLoader(),
                    new Class[]{ProfileRepo.class},
                    (proxy, method, args) -> switch (method.getName()) {
                        case "toString" -> "TestProfileRepo";
                        case "hashCode" -> System.identityHashCode(proxy);
                        case "equals" -> proxy == args[0];
                        case "findByEmail" -> {
                            String email = (String) args[0];
                            Profile p = new Profile();
                            p.setEmail(email);
                            p.setName("Patient A");
                            yield Optional.of(p);
                        }
                        case "save" -> args[0];
                        default -> null;
                    }
            );
        }

        @Bean
        JavaMailSender javaMailSender() {
            return new JavaMailSenderImpl();
        }

        @Bean
        EmailService emailService() {
            return new EmailService() {
                @Override
                public void sendAppointmentConfirmation(String to, String doctorName, String date, String time) {
                    // no-op in test
                }
            };
        }
    }

    // --- Unauthenticated / 401 checks ---

    @Test
    void unauthorizedRequests_return401() throws Exception {
        mockMvc.perform(get("/api/doctors/7/dashboard"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(put("/api/doctors/7")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Hack\"}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/profile/patientA@gmail.com"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/appointments/patientA@gmail.com"))
                .andExpect(status().isUnauthorized());
    }

    // --- Public Doctor API ---

    @Test
    void publicGetDoctors_isPermittedWithoutAuthAndExcludesPassword() throws Exception {
        mockMvc.perform(get("/api/doctors"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Doctor A"))
                .andExpect(jsonPath("$[0].password").doesNotExist());
    }

    // --- Doctor Authorization & Ownership ---

    @Test
    void doctorA_canAccessOwnDashboard() throws Exception {
        mockMvc.perform(get("/api/doctors/7/dashboard")
                        .header("Authorization", "Bearer " + doctorAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalAppointments").value(0));
    }

    @Test
    void doctorA_cannotAccessDoctorBDashboard() throws Exception {
        mockMvc.perform(get("/api/doctors/8/dashboard")
                        .header("Authorization", "Bearer " + doctorAToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void doctorA_cannotAccessDoctorBAppointments() throws Exception {
        mockMvc.perform(get("/api/doctors/8/appointments")
                        .header("Authorization", "Bearer " + doctorAToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void doctorA_cannotUpdateDoctorBProfile() throws Exception {
        mockMvc.perform(put("/api/doctors/8")
                        .header("Authorization", "Bearer " + doctorAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Hacked\",\"experience\":\"10 Years\",\"fees\":999,\"about\":\"x\",\"available\":false}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void patient_cannotAccessDoctorDashboardOrUpdateDoctor() throws Exception {
        mockMvc.perform(get("/api/doctors/7/dashboard")
                        .header("Authorization", "Bearer " + patientAToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/doctors/7")
                        .header("Authorization", "Bearer " + patientAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Hacked\"}"))
                .andExpect(status().isForbidden());
    }

    // --- Patient Profile & Appointment Ownership ---

    @Test
    void patientA_canAccessOwnProfile_andCannotAccessPatientBProfile() throws Exception {
        mockMvc.perform(get("/api/profile/patientA@gmail.com")
                        .header("Authorization", "Bearer " + patientAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("patientA@gmail.com"));

        mockMvc.perform(get("/api/profile/patientB@gmail.com")
                        .header("Authorization", "Bearer " + patientAToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/profile/patientB@gmail.com")
                        .header("Authorization", "Bearer " + patientAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Hacked\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void patientA_cannotAccessOrModifyPatientBAppointments() throws Exception {
        mockMvc.perform(get("/api/appointments/patientB@gmail.com")
                        .header("Authorization", "Bearer " + patientAToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/appointments/pay/500")
                        .header("Authorization", "Bearer " + patientAToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/appointments/500")
                        .header("Authorization", "Bearer " + patientAToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void patientB_canPayOwnAppointment() throws Exception {
        mockMvc.perform(put("/api/appointments/pay/500")
                        .header("Authorization", "Bearer " + patientBToken))
                .andExpect(status().isOk());
    }

    @Test
    void doctorA_cannotDeleteDoctorBAppointment() throws Exception {
        mockMvc.perform(delete("/api/appointments/500")
                        .header("Authorization", "Bearer " + doctorAToken))
                .andExpect(status().isForbidden());
    }

    // --- Signup Email Collision ---

    @Test
    void signup_rejectsDuplicatePatientEmail_andDoctorEmail() throws Exception {
        mockMvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Dup\",\"email\":\"patientA@gmail.com\",\"password\":\"secret123\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("An account already exists with this email."));

        mockMvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Sneaky\",\"email\":\"doctorA@gmail.com\",\"password\":\"secret123\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("An account already exists with this email."));
    }
}
