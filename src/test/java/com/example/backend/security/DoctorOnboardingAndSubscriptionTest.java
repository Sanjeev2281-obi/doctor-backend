package com.example.backend.security;

import com.example.backend.SecurityConfig;
import com.example.backend.controller.*;
import com.example.backend.entity.*;
import com.example.backend.repository.AppointmentRepository;
import com.example.backend.repository.DoctorRepository;
import com.example.backend.repository.SubscriptionRepository;
import com.example.backend.repository.UserRepository;
import com.example.backend.service.EmailService;
import com.example.backend.service.SubscriptionService;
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
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest({
        AuthController.class,
        DoctorController.class,
        AppointmentController.class,
        SubscriptionController.class
})
@Import({
        SecurityConfig.class,
        ApiExceptionHandler.class,
        JwtAuthenticationEntryPoint.class,
        JwtFilter.class,
        JwtUtil.class,
        AuthService.class,
        SubscriptionService.class,
        DoctorOnboardingAndSubscriptionTest.TestConfig.class
})
@TestPropertySource(properties = "jwt.secret=test-only-jwt-secret-key-32-chars-min")
@TestExecutionListeners(
        listeners = DependencyInjectionTestExecutionListener.class,
        mergeMode = TestExecutionListeners.MergeMode.REPLACE_DEFAULTS
)
class DoctorOnboardingAndSubscriptionTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtUtil jwtUtil;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @BeforeEach
    void resetState() {
        TestConfig.DOCTORS.clear();
        TestConfig.USERS.clear();
        TestConfig.APPOINTMENTS.clear();
        TestConfig.SUBSCRIPTIONS.clear();
        TestConfig.DOC_SEQ.set(10);
        TestConfig.APP_SEQ.set(100);

        User patient = new User();
        patient.setId(1L);
        patient.setName("Patient One");
        patient.setEmail("patient1@gmail.com");
        patient.setPassword(passwordEncoder.encode("patient123"));
        patient.setRole(Role.PATIENT);
        TestConfig.USERS.add(patient);

        User admin = new User();
        admin.setId(2L);
        admin.setName("Admin User");
        admin.setEmail("admin@clinic.com");
        admin.setPassword(passwordEncoder.encode("admin123"));
        admin.setRole(Role.ADMIN);
        TestConfig.USERS.add(admin);

        Doctor docA = new Doctor();
        docA.setId(1L);
        docA.setName("Dr. Alpha");
        docA.setEmail("alpha@clinic.com");
        docA.setPassword(passwordEncoder.encode("alpha123"));
        docA.setSpeciality("General physician");
        docA.setDegree("MBBS");
        docA.setExperience("5 Years");
        docA.setFees(400.0);
        docA.setImage("doc1");
        docA.setAvailable(true);
        docA.setRole(Role.DOCTOR);
        TestConfig.DOCTORS.add(docA);

        Doctor docB = new Doctor();
        docB.setId(2L);
        docB.setName("Dr. Beta");
        docB.setEmail("beta@clinic.com");
        docB.setPassword(passwordEncoder.encode("beta123"));
        docB.setSpeciality("Dermatologist");
        docB.setDegree("MD");
        docB.setExperience("6 Years");
        docB.setFees(600.0);
        docB.setImage("doc2");
        docB.setAvailable(true);
        docB.setRole(Role.DOCTOR);
        TestConfig.DOCTORS.add(docB);
    }

    @TestConfiguration
    static class TestConfig {
        static final List<Doctor> DOCTORS = new ArrayList<>();
        static final List<User> USERS = new ArrayList<>();
        static final List<Appointment> APPOINTMENTS = new ArrayList<>();
        static final Map<Long, Subscription> SUBSCRIPTIONS = new HashMap<>();
        static final AtomicLong DOC_SEQ = new AtomicLong(10);
        static final AtomicLong APP_SEQ = new AtomicLong(100);

        @Bean
        DoctorRepository doctorRepository() {
            return (DoctorRepository) Proxy.newProxyInstance(
                    DoctorRepository.class.getClassLoader(),
                    new Class[]{DoctorRepository.class},
                    (proxy, method, args) -> switch (method.getName()) {
                        case "toString" -> "OnboardingDoctorRepo";
                        case "hashCode" -> System.identityHashCode(proxy);
                        case "equals" -> proxy == args[0];
                        case "findAll" -> new ArrayList<>(DOCTORS);
                        case "count" -> (long) DOCTORS.size();
                        case "findById" -> {
                            Long id = (Long) args[0];
                            yield DOCTORS.stream().filter(d -> Objects.equals(d.getId(), id)).findFirst();
                        }
                        case "findByEmail" -> {
                            String email = (String) args[0];
                            yield DOCTORS.stream().filter(d -> d.getEmail().equalsIgnoreCase(email)).findFirst();
                        }
                        case "save" -> {
                            Doctor d = (Doctor) args[0];
                            if (d.getId() == null) {
                                d.setId(DOC_SEQ.incrementAndGet());
                                DOCTORS.add(d);
                            }
                            yield d;
                        }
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
                        case "toString" -> "OnboardingUserRepo";
                        case "hashCode" -> System.identityHashCode(proxy);
                        case "equals" -> proxy == args[0];
                        case "findAll" -> new ArrayList<>(USERS);
                        case "findByEmail" -> {
                            String email = (String) args[0];
                            yield USERS.stream().filter(u -> u.getEmail().equalsIgnoreCase(email)).toList();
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
                        case "toString" -> "OnboardingAppointmentRepo";
                        case "hashCode" -> System.identityHashCode(proxy);
                        case "equals" -> proxy == args[0];
                        case "findById" -> {
                            Long id = (Long) args[0];
                            yield APPOINTMENTS.stream().filter(a -> Objects.equals(a.getId(), id)).findFirst();
                        }
                        case "findByDoctorId" -> {
                            Long docId = (Long) args[0];
                            yield APPOINTMENTS.stream()
                                    .filter(a -> a.getDoctor() != null && Objects.equals(a.getDoctor().getId(), docId))
                                    .toList();
                        }
                        case "findByUserEmail" -> {
                            String email = (String) args[0];
                            yield APPOINTMENTS.stream().filter(a -> email.equalsIgnoreCase(a.getUserEmail())).toList();
                        }
                        case "existsByDoctorIdAndDateAndTime" -> {
                            Long docId = (Long) args[0];
                            String date = (String) args[1];
                            String time = (String) args[2];
                            yield APPOINTMENTS.stream().anyMatch(a ->
                                    a.getDoctor() != null && Objects.equals(a.getDoctor().getId(), docId)
                                            && Objects.equals(a.getDate(), date)
                                            && Objects.equals(a.getTime(), time));
                        }
                        case "existsByDoctorNameAndDateAndTime" -> false;
                        case "save" -> {
                            Appointment a = (Appointment) args[0];
                            if (a.getId() == null) {
                                a.setId(APP_SEQ.incrementAndGet());
                                APPOINTMENTS.add(a);
                            }
                            yield a;
                        }
                        default -> null;
                    }
            );
        }

        @Bean
        SubscriptionRepository subscriptionRepository() {
            return (SubscriptionRepository) Proxy.newProxyInstance(
                    SubscriptionRepository.class.getClassLoader(),
                    new Class[]{SubscriptionRepository.class},
                    (proxy, method, args) -> switch (method.getName()) {
                        case "toString" -> "OnboardingSubscriptionRepo";
                        case "hashCode" -> System.identityHashCode(proxy);
                        case "equals" -> proxy == args[0];
                        case "findByDoctorId" -> {
                            Long docId = (Long) args[0];
                            yield Optional.ofNullable(SUBSCRIPTIONS.get(docId));
                        }
                        case "findAll" -> new ArrayList<>(SUBSCRIPTIONS.values());
                        case "save" -> {
                            Subscription s = (Subscription) args[0];
                            if (s.getId() == null) {
                                s.setId(s.getDoctor().getId());
                            }
                            SUBSCRIPTIONS.put(s.getDoctor().getId(), s);
                            yield s;
                        }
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
                }
            };
        }
    }

    @Test
    void registerDoctor_hashesPassword_appearsInListing_andCanLogin() throws Exception {
        String payload = """
                {
                  "name": "Dr. Priya Nair",
                  "email": "priya@clinic.com",
                  "password": "mySecretPassword",
                  "speciality": "Neurologist",
                  "degree": "MBBS, DM",
                  "experience": "7 Years",
                  "fees": 800,
                  "about": "Neurology specialist",
                  "image": "doc4",
                  "available": true,
                  "address": { "line1": "MG Road", "line2": "Bengaluru" }
                }
                """;

        mockMvc.perform(post("/api/auth/register-doctor")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Dr. Priya Nair"))
                .andExpect(jsonPath("$.role").value("DOCTOR"))
                .andExpect(jsonPath("$.password").doesNotExist());

        Doctor created = TestConfig.DOCTORS.stream()
                .filter(d -> "priya@clinic.com".equals(d.getEmail()))
                .findFirst()
                .orElseThrow();
        assertNotEquals("mySecretPassword", created.getPassword());
        assertTrue(passwordEncoder.matches("mySecretPassword", created.getPassword()));

        // Appears in public GET /api/doctors
        mockMvc.perform(get("/api/doctors"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.email=='priya@clinic.com')].name").value("Dr. Priya Nair"));

        // Can log in normally as DOCTOR
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"priya@clinic.com\",\"password\":\"mySecretPassword\",\"role\":\"DOCTOR\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.role").value("DOCTOR"))
                .andExpect(jsonPath("$.token").isNotEmpty());

        // Registered doctor CANNOT log in through PATIENT login
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"priya@clinic.com\",\"password\":\"mySecretPassword\",\"role\":\"PATIENT\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Invalid login role. This account is registered as a DOCTOR."));
    }

    @Test
    void registerDoctor_rejectsDuplicateEmail() throws Exception {
        String dupDoc = """
                {
                  "name": "Dr. Dup",
                  "email": "alpha@clinic.com",
                  "password": "password123",
                  "speciality": "General physician",
                  "degree": "MBBS",
                  "experience": "2 Years",
                  "fees": 300
                }
                """;

        mockMvc.perform(post("/api/auth/register-doctor")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(dupDoc))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("An account already exists with this email."));
    }

    @Test
    void doctorProfileUpdate_enforcesOwnership_andAllowsSpecialityDegreeImage() throws Exception {
        String tokenA = jwtUtil.generateToken("alpha@clinic.com");

        mockMvc.perform(put("/api/doctors/1")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Dr. Alpha Updated\",\"speciality\":\"Neurologist\",\"degree\":\"MD\",\"image\":\"doc5\",\"experience\":\"8 Years\",\"fees\":750,\"about\":\"Updated\",\"available\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Dr. Alpha Updated"))
                .andExpect(jsonPath("$.speciality").value("Neurologist"))
                .andExpect(jsonPath("$.degree").value("MD"))
                .andExpect(jsonPath("$.image").value("doc5"));

        // Cannot update Doctor B
        mockMvc.perform(put("/api/doctors/2")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Hacked\",\"experience\":\"1 Year\",\"fees\":100,\"about\":\"x\",\"available\":false}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void doctorAppointmentLifecycle_enforcesOwnership() throws Exception {
        Doctor docA = TestConfig.DOCTORS.get(0);
        Appointment app = new Appointment();
        app.setId(55L);
        app.setDoctor(docA);
        app.setDoctorName(docA.getName());
        app.setUserEmail("patient1@gmail.com");
        app.setDate("Mon Dec 28 2026");
        app.setTime("10:00 AM");
        app.setStatus(AppointmentStatus.BOOKED);
        app.setCreatedAt(LocalDateTime.now());
        TestConfig.APPOINTMENTS.add(app);

        String tokenA = jwtUtil.generateToken("alpha@clinic.com");
        String tokenB = jwtUtil.generateToken("beta@clinic.com");

        // Doctor B cannot update Doctor A's appointment
        mockMvc.perform(put("/api/appointments/55/status")
                        .header("Authorization", "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"CONFIRMED\"}"))
                .andExpect(status().isForbidden());

        // Doctor A can accept and complete
        mockMvc.perform(put("/api/appointments/55/status")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"CONFIRMED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"));

        mockMvc.perform(put("/api/appointments/55/status")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"COMPLETED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));

        // Invalid: COMPLETED -> CONFIRMED
        mockMvc.perform(put("/api/appointments/55/status")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"CONFIRMED\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Invalid status transition"));

        // Invalid: BOOKED -> COMPLETED (must be CONFIRMED first)
        Appointment booked = new Appointment();
        booked.setId(56L);
        booked.setDoctor(docA);
        booked.setUserEmail("patient1@gmail.com");
        booked.setStatus(AppointmentStatus.BOOKED);
        booked.setCreatedAt(LocalDateTime.now());
        TestConfig.APPOINTMENTS.add(booked);

        mockMvc.perform(put("/api/appointments/56/status")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"COMPLETED\"}"))
                .andExpect(status().isBadRequest());

        // Valid: BOOKED -> REJECTED, then Invalid: REJECTED -> COMPLETED
        mockMvc.perform(put("/api/appointments/56/status")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"REJECTED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"));

        mockMvc.perform(put("/api/appointments/56/status")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"COMPLETED\"}"))
                .andExpect(status().isBadRequest());

        // Invalid: CANCELLED -> CONFIRMED
        Appointment cancelled = new Appointment();
        cancelled.setId(57L);
        cancelled.setDoctor(docA);
        cancelled.setUserEmail("patient1@gmail.com");
        cancelled.setStatus(AppointmentStatus.CANCELLED);
        cancelled.setCreatedAt(LocalDateTime.now());
        TestConfig.APPOINTMENTS.add(cancelled);

        mockMvc.perform(put("/api/appointments/57/status")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"CONFIRMED\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void subscriptionActivation_andMonthlyLimitEnforcement() throws Exception {
        Doctor docA = TestConfig.DOCTORS.get(0);
        String tokenA = jwtUtil.generateToken("alpha@clinic.com");
        String patientToken = jwtUtil.generateToken("patient1@gmail.com");

        // Patient cannot activate subscription
        mockMvc.perform(post("/api/subscriptions/activate")
                        .header("Authorization", "Bearer " + patientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"plan\":\"PRO\"}"))
                .andExpect(status().isForbidden());

        // Seed 10 appointments in current month for Doctor A (FREE plan limit = 10)
        for (int i = 1; i <= 10; i++) {
            Appointment a = new Appointment();
            a.setId((long) (200 + i));
            a.setDoctor(docA);
            a.setDoctorName(docA.getName());
            a.setUserEmail("patient1@gmail.com");
            a.setDate("Mon Dec 28 2026");
            a.setTime("0" + (i % 9 + 1) + ":00 AM");
            a.setStatus(AppointmentStatus.BOOKED);
            a.setCreatedAt(LocalDateTime.now());
            TestConfig.APPOINTMENTS.add(a);
        }

        // 11th appointment on FREE plan is blocked by backend
        mockMvc.perform(post("/api/appointments")
                        .header("Authorization", "Bearer " + patientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"doctor\":{\"id\":1},\"date\":\"Tue Dec 29 2026\",\"time\":\"11:30 AM\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("Subscription limit reached"));

        // Doctor A activates PRO plan (limit = 50/month)
        mockMvc.perform(post("/api/subscriptions/activate")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"plan\":\"PRO\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.plan").value("PRO"))
                .andExpect(jsonPath("$.monthlyLimit").value(50));

        // Now 11th appointment succeeds
        mockMvc.perform(post("/api/appointments")
                        .header("Authorization", "Bearer " + patientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"doctor\":{\"id\":1},\"date\":\"Tue Dec 29 2026\",\"time\":\"11:30 AM\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("BOOKED"));
    }

    @Test
    void expiredSubscription_behavesAsFree_andPremiumIsUnlimited() throws Exception {
        Doctor docA = TestConfig.DOCTORS.get(0);
        String tokenA = jwtUtil.generateToken("alpha@clinic.com");
        String patientToken = jwtUtil.generateToken("patient1@gmail.com");

        // Expired PRO subscription behaves as FREE (limit = 10)
        Subscription expiredPro = new Subscription();
        expiredPro.setId(1L);
        expiredPro.setDoctor(docA);
        expiredPro.setPlan(SubscriptionPlan.PRO);
        expiredPro.setActive(true);
        expiredPro.setStartDate(LocalDate.now().minusDays(40));
        expiredPro.setExpiryDate(LocalDate.now().minusDays(1));
        TestConfig.SUBSCRIPTIONS.put(1L, expiredPro);

        for (int i = 1; i <= 10; i++) {
            Appointment a = new Appointment();
            a.setId((long) (300 + i));
            a.setDoctor(docA);
            a.setDoctorName(docA.getName());
            a.setUserEmail("patient1@gmail.com");
            a.setDate("Mon Dec 28 2026");
            a.setTime("Slot " + i);
            a.setStatus(AppointmentStatus.BOOKED);
            a.setCreatedAt(LocalDateTime.now());
            TestConfig.APPOINTMENTS.add(a);
        }

        mockMvc.perform(post("/api/appointments")
                        .header("Authorization", "Bearer " + patientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"doctor\":{\"id\":1},\"date\":\"Wed Dec 30 2026\",\"time\":\"09:00 AM\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("Subscription limit reached"));

        // Activate PREMIUM (unlimited) and verify 60+ appointments are allowed
        mockMvc.perform(post("/api/subscriptions/activate")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"plan\":\"PREMIUM\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.plan").value("PREMIUM"))
                .andExpect(jsonPath("$.unlimited").value(true));

        for (int i = 11; i <= 60; i++) {
            Appointment a = new Appointment();
            a.setId((long) (300 + i));
            a.setDoctor(docA);
            a.setDoctorName(docA.getName());
            a.setUserEmail("patient1@gmail.com");
            a.setDate("Mon Dec 28 2026");
            a.setTime("Slot " + i);
            a.setStatus(AppointmentStatus.BOOKED);
            a.setCreatedAt(LocalDateTime.now());
            TestConfig.APPOINTMENTS.add(a);
        }

        mockMvc.perform(post("/api/appointments")
                        .header("Authorization", "Bearer " + patientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"doctor\":{\"id\":1},\"date\":\"Wed Dec 30 2026\",\"time\":\"09:30 AM\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("BOOKED"));
    }

    @Test
    void concurrentBookings_cannotBypassMonthlyLimit() throws Exception {
        Doctor docA = TestConfig.DOCTORS.get(0);
        String patientToken = jwtUtil.generateToken("patient1@gmail.com");

        // 9 of 10 FREE appointments already booked
        for (int i = 1; i <= 9; i++) {
            Appointment a = new Appointment();
            a.setId((long) (400 + i));
            a.setDoctor(docA);
            a.setDoctorName(docA.getName());
            a.setUserEmail("patient1@gmail.com");
            a.setDate("Mon Dec 28 2026");
            a.setTime("Slot " + i);
            a.setStatus(AppointmentStatus.BOOKED);
            a.setCreatedAt(LocalDateTime.now());
            TestConfig.APPOINTMENTS.add(a);
        }

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        Callable<Integer> book10am = () -> {
            ready.countDown();
            start.await(5, TimeUnit.SECONDS);
            return mockMvc.perform(post("/api/appointments")
                            .header("Authorization", "Bearer " + patientToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"doctor\":{\"id\":1},\"date\":\"Thu Dec 31 2026\",\"time\":\"10:00 AM\"}"))
                    .andReturn().getResponse().getStatus();
        };

        Callable<Integer> book11am = () -> {
            ready.countDown();
            start.await(5, TimeUnit.SECONDS);
            return mockMvc.perform(post("/api/appointments")
                            .header("Authorization", "Bearer " + patientToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"doctor\":{\"id\":1},\"date\":\"Thu Dec 31 2026\",\"time\":\"11:00 AM\"}"))
                    .andReturn().getResponse().getStatus();
        };

        Future<Integer> f1 = pool.submit(book10am);
        Future<Integer> f2 = pool.submit(book11am);
        assertTrue(ready.await(5, TimeUnit.SECONDS));
        start.countDown();

        List<Integer> statuses = List.of(f1.get(5, TimeUnit.SECONDS), f2.get(5, TimeUnit.SECONDS));
        pool.shutdown();

        assertEquals(1, statuses.stream().filter(s -> s == 200).count());
        assertEquals(1, statuses.stream().filter(s -> s == 403).count());
    }

    @Test
    void login_enforcesRequestedRoleAcrossPatientDoctorAndAdmin() throws Exception {
        // Patient login
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"patient1@gmail.com\",\"password\":\"patient123\",\"role\":\"PATIENT\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.role").value("PATIENT"));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"alpha@clinic.com\",\"password\":\"alpha123\",\"role\":\"PATIENT\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Invalid login role. This account is registered as a DOCTOR."));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"admin@clinic.com\",\"password\":\"admin123\",\"role\":\"PATIENT\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Invalid login role. This account is registered as a ADMIN."));

        // Doctor login
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"alpha@clinic.com\",\"password\":\"alpha123\",\"role\":\"DOCTOR\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.role").value("DOCTOR"));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"patient1@gmail.com\",\"password\":\"patient123\",\"role\":\"DOCTOR\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Invalid login role. This account is registered as a PATIENT."));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"admin@clinic.com\",\"password\":\"admin123\",\"role\":\"DOCTOR\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Invalid login role. This account is registered as a ADMIN."));

        // Admin login
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"admin@clinic.com\",\"password\":\"admin123\",\"role\":\"ADMIN\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.role").value("ADMIN"));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"patient1@gmail.com\",\"password\":\"patient123\",\"role\":\"ADMIN\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"alpha@clinic.com\",\"password\":\"alpha123\",\"role\":\"ADMIN\"}"))
                .andExpect(status().isForbidden());

        // Wrong password returns 401 (does not leak role)
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"alpha@clinic.com\",\"password\":\"wrongpass\",\"role\":\"PATIENT\"}"))
                .andExpect(status().isUnauthorized());
    }
}
