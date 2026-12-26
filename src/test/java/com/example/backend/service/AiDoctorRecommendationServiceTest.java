package com.example.backend.service;

import com.example.backend.dto.AiRecommendResponse;
import com.example.backend.entity.Doctor;
import com.example.backend.repository.DoctorRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class AiDoctorRecommendationServiceTest {

    private List<Doctor> storedDoctors;
    private DoctorRepository doctorRepository;
    private ObjectMapper objectMapper;
    private RestClient.Builder restClientBuilder;
    private MockRestServiceServer mockServer;
    private AiDoctorRecommendationService service;

    @BeforeEach
    void setUp() {
        storedDoctors = List.of();
        doctorRepository = (DoctorRepository) Proxy.newProxyInstance(
                DoctorRepository.class.getClassLoader(),
                new Class[]{DoctorRepository.class},
                (proxy, method, args) -> {
                    if ("findAll".equals(method.getName())) {
                        return storedDoctors;
                    }
                    throw new UnsupportedOperationException("Unexpected method: " + method.getName());
                }
        );
        objectMapper = new ObjectMapper();
        restClientBuilder = RestClient.builder();
        mockServer = MockRestServiceServer.bindTo(restClientBuilder).build();
        service = new AiDoctorRecommendationService(
                doctorRepository,
                objectMapper,
                restClientBuilder.build(),
                "test-gemini-key",
                "gemini-3.5-flash-lite"
        );
    }

    private Doctor createDoctor(Long id, String name, String speciality, boolean available) {
        Doctor doc = new Doctor();
        doc.setId(id);
        doc.setName(name);
        doc.setEmail(name.toLowerCase().replace(" ", ".") + "@clinic.com");
        doc.setPassword("super-secret-hashed-password");
        doc.setSpeciality(speciality);
        doc.setExperience("8 Years");
        doc.setDegree("MBBS, MD");
        doc.setFees(500.0);
        doc.setAbout("Experienced specialist in " + speciality);
        doc.setImage("doc" + id);
        doc.setAvailable(available);
        return doc;
    }

    @Test
    void recommendDoctors_validatesIdsAndExcludesSensitiveFields() throws Exception {
        Doctor doc1 = createDoctor(1L, "Dr. Asha Rao", "General physician", true);
        Doctor doc2 = createDoctor(2L, "Dr. Vikram Sen", "Neurologist", true);
        Doctor doc3 = createDoctor(3L, "Dr. Offline", "General physician", false);
        storedDoctors = List.of(doc1, doc2, doc3);

        String geminiPayload = """
                {
                  "speciality": "General physician",
                  "note": "Seek emergency care if breathing worsens.",
                  "recommendations": [
                    {"doctorId": 1, "reason": "Handles fever and respiratory symptoms."},
                    {"doctorId": 999, "reason": "Invented doctor that must be ignored."},
                    {"doctorId": 3, "reason": "Unavailable doctor that must be ignored."},
                    {"doctorId": 1, "reason": "Duplicate ID that must be ignored."}
                  ]
                }
                """;

        String geminiEnvelope = objectMapper.writeValueAsString(
                Map.of("candidates", List.of(
                        Map.of("content", Map.of(
                                "parts", List.of(Map.of("text", geminiPayload))
                        ))
                ))
        );

        mockServer.expect(requestTo("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("x-goog-api-key", "test-gemini-key"))
                .andExpect(content().string(containsString("Dr. Asha Rao")))
                .andExpect(content().string(not(containsString("super-secret-hashed-password"))))
                .andExpect(content().string(not(containsString("Dr. Offline"))))
                .andRespond(withSuccess(geminiEnvelope, MediaType.APPLICATION_JSON));

        AiRecommendResponse response = service.recommendDoctors("I have fever, cough and difficulty breathing");

        mockServer.verify();
        assertEquals("General physician", response.getSpeciality());
        assertEquals("Seek emergency care if breathing worsens.", response.getNote());
        assertEquals(AiDoctorRecommendationService.DISCLAIMER, response.getDisclaimer());
        assertEquals(1, response.getRecommendations().size());
        assertEquals(1L, response.getRecommendations().get(0).getDoctor().getId());
        assertEquals("Dr. Asha Rao", response.getRecommendations().get(0).getDoctor().getName());
        assertEquals("Handles fever and respiratory symptoms.", response.getRecommendations().get(0).getReason());
    }

    @Test
    void recommendDoctors_rejectsEmptySymptoms() {
        AiRecommendationException ex = assertThrows(
                AiRecommendationException.class,
                () -> service.recommendDoctors("   ")
        );
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
    }

    @Test
    void recommendDoctors_failsGracefullyWhenApiKeyMissing() {
        storedDoctors = List.of(createDoctor(1L, "Dr. Asha Rao", "General physician", true));

        AiDoctorRecommendationService noKeyService = new AiDoctorRecommendationService(
                doctorRepository,
                objectMapper,
                RestClient.builder(),
                "",
                "gemini-3.5-flash-lite"
        );

        AiRecommendationException ex = assertThrows(
                AiRecommendationException.class,
                () -> noKeyService.recommendDoctors("I have a headache")
        );
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, ex.getStatus());
    }

    @Test
    void recommendDoctors_handlesInvalidGeminiJson() throws Exception {
        storedDoctors = List.of(createDoctor(1L, "Dr. Asha Rao", "General physician", true));

        String geminiEnvelope = objectMapper.writeValueAsString(
                Map.of("candidates", List.of(
                        Map.of("content", Map.of(
                                "parts", List.of(Map.of("text", "not valid json"))
                        ))
                ))
        );

        mockServer.expect(requestTo("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent"))
                .andRespond(withSuccess(geminiEnvelope, MediaType.APPLICATION_JSON));

        AiRecommendationException ex = assertThrows(
                AiRecommendationException.class,
                () -> service.recommendDoctors("I have a fever")
        );
        assertEquals(HttpStatus.BAD_GATEWAY, ex.getStatus());
    }
}
