package com.example.backend.controller;

import com.example.backend.SecurityConfig;
import com.example.backend.dto.AiRecommendResponse;
import com.example.backend.dto.AiRecommendResponse.RecommendedDoctor;
import com.example.backend.dto.DoctorResponse;
import com.example.backend.repository.DoctorRepository;
import com.example.backend.repository.UserRepository;
import com.example.backend.security.AuthService;
import com.example.backend.security.JwtAuthenticationEntryPoint;
import com.example.backend.security.JwtFilter;
import com.example.backend.security.JwtUtil;
import com.example.backend.service.AiDoctorRecommendationService;
import com.example.backend.service.AiRecommendationException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestExecutionListeners;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.support.DependencyInjectionTestExecutionListener;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.client.RestClient;

import java.lang.reflect.Proxy;
import java.util.List;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AiController.class)
@Import({
        SecurityConfig.class,
        ApiExceptionHandler.class,
        JwtAuthenticationEntryPoint.class,
        JwtFilter.class,
        JwtUtil.class,
        AuthService.class,
        AiControllerTest.StubConfig.class
})
@TestPropertySource(properties = "jwt.secret=test-only-jwt-secret-key-32-chars-min")
@TestExecutionListeners(
        listeners = DependencyInjectionTestExecutionListener.class,
        mergeMode = TestExecutionListeners.MergeMode.REPLACE_DEFAULTS
)
class AiControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @TestConfiguration
    static class StubConfig {
        @Bean
        DoctorRepository doctorRepository() {
            return (DoctorRepository) Proxy.newProxyInstance(
                    DoctorRepository.class.getClassLoader(),
                    new Class[]{DoctorRepository.class},
                    (proxy, method, args) -> switch (method.getName()) {
                        case "toString" -> "StubDoctorRepository";
                        case "hashCode" -> System.identityHashCode(proxy);
                        case "equals" -> proxy == args[0];
                        case "findByEmail" -> java.util.Optional.of(new com.example.backend.entity.Doctor());
                        case "count" -> 10L;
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
                        case "toString" -> "StubUserRepository";
                        case "hashCode" -> System.identityHashCode(proxy);
                        case "equals" -> proxy == args[0];
                        default -> List.of();
                    }
            );
        }

        @Bean
        AiDoctorRecommendationService aiDoctorRecommendationService(DoctorRepository doctorRepository) {
            return new AiDoctorRecommendationService(
                    doctorRepository,
                    new ObjectMapper(),
                    RestClient.builder(),
                    "test-key",
                    "gemini-3.5-flash-lite"
            ) {
                @Override
                public AiRecommendResponse recommendDoctors(String symptoms) {
                    if ("TriggerError".equals(symptoms)) {
                        throw new AiRecommendationException(
                                HttpStatus.BAD_GATEWAY,
                                "Unable to get AI recommendations right now."
                        );
                    }
                    DoctorResponse doc = new DoctorResponse();
                    doc.setId(5L);
                    doc.setName("Dr. Meera Patel");
                    doc.setSpeciality("Dermatologist");
                    doc.setExperience("6 Years");
                    doc.setFees(600.0);
                    doc.setAvailable(true);

                    return new AiRecommendResponse(
                            "Dermatologist",
                            null,
                            AiDoctorRecommendationService.DISCLAIMER,
                            List.of(new RecommendedDoctor(doc, "Specializes in skin rashes."))
                    );
                }
            };
        }
    }

    @Test
    void recommend_permitsPublicAccessAndReturnsRecommendations() throws Exception {
        mockMvc.perform(post("/api/ai/recommend")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"symptoms\":\"Itchy red skin rash\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.speciality").value("Dermatologist"))
                .andExpect(jsonPath("$.recommendations[0].doctor.id").value(5))
                .andExpect(jsonPath("$.recommendations[0].doctor.name").value("Dr. Meera Patel"))
                .andExpect(jsonPath("$.recommendations[0].reason").value("Specializes in skin rashes."));
    }

    @Test
    void recommend_returnsBadRequestForBlankSymptoms() throws Exception {
        mockMvc.perform(post("/api/ai/recommend")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"symptoms\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Validation failed"));
    }

    @Test
    void recommend_returnsFriendlyErrorWhenServiceFails() throws Exception {
        mockMvc.perform(post("/api/ai/recommend")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"symptoms\":\"TriggerError\"}"))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.error").value("AI recommendation error"))
                .andExpect(jsonPath("$.message").value("Unable to get AI recommendations right now."));
    }
}
