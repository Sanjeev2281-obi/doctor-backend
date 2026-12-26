package com.example.backend.service;

import com.example.backend.dto.AiRecommendResponse;
import com.example.backend.dto.AiRecommendResponse.RecommendedDoctor;
import com.example.backend.dto.DoctorResponse;
import com.example.backend.entity.Doctor;
import com.example.backend.repository.DoctorRepository;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.Duration;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class AiDoctorRecommendationService {

    private static final Logger log = LoggerFactory.getLogger(AiDoctorRecommendationService.class);

    public static final String DISCLAIMER =
            "AI recommendations are for guidance only and are not a medical diagnosis. For emergencies, seek immediate medical attention.";

    private static final int MAX_RECOMMENDATIONS = 3;
    private static final String GEMINI_API_BASE = "https://generativelanguage.googleapis.com/v1beta/models";

    private static final String SYSTEM_PROMPT = """
            You are a medical doctor recommendation assistant.
            Follow these rules strictly:
            1. You are a medical doctor recommendation assistant.
            2. You are NOT a diagnostic system.
            3. Do NOT diagnose diseases or claim a patient has a specific condition.
            4. Infer the most appropriate medical speciality from the user's symptoms.
            5. Recommend ONLY doctors from the supplied doctor catalog.
            6. Never invent doctor IDs, names, or specialities.
            7. Return valid JSON only matching this exact schema:
               {
                 "speciality": "<recommended speciality>",
                 "note": "<brief non-diagnostic guidance or emergency advice if applicable>",
                 "recommendations": [
                   {
                     "doctorId": <number>,
                     "reason": "<short reason why this doctor is suitable>"
                   }
                 ]
               }
            8. If symptoms are unclear, recommend the closest appropriate speciality (such as General physician) and explain briefly in "note".
            9. Do not provide dangerous medical treatment instructions or prescriptions.
            10. For serious or emergency symptoms (e.g., chest pain, severe difficulty breathing, sudden weakness, severe bleeding, loss of consciousness), clearly tell the user in "note" to seek immediate emergency medical care.
            11. Return at most 3 recommendations, ordered by suitability. Only use doctorId values present in the supplied catalog.
            """;

    private final DoctorRepository doctorRepository;
    private final ObjectMapper objectMapper;
    private final RestClient restClient;
    private final String geminiApiKey;
    private final String geminiModel;

    @Autowired
    public AiDoctorRecommendationService(
            DoctorRepository doctorRepository,
            ObjectMapper objectMapper,
            RestClient.Builder restClientBuilder,
            @Value("${gemini.api.key:}") String geminiApiKey,
            @Value("${gemini.model:gemini-3.5-flash-lite}") String geminiModel) {
        this(
                doctorRepository,
                objectMapper,
                buildRestClientWithTimeouts(restClientBuilder),
                geminiApiKey,
                geminiModel
        );
    }

    AiDoctorRecommendationService(
            DoctorRepository doctorRepository,
            ObjectMapper objectMapper,
            RestClient restClient,
            String geminiApiKey,
            String geminiModel) {
        this.doctorRepository = doctorRepository;
        this.objectMapper = objectMapper;
        this.restClient = restClient;
        this.geminiApiKey = resolveApiKey(geminiApiKey);
        this.geminiModel = (geminiModel == null || geminiModel.isBlank()) ? "gemini-3.5-flash-lite" : geminiModel.trim();
    }

    private static RestClient buildRestClientWithTimeouts(RestClient.Builder restClientBuilder) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout((int) Duration.ofSeconds(10).toMillis());
        requestFactory.setReadTimeout((int) Duration.ofSeconds(25).toMillis());
        return restClientBuilder.requestFactory(requestFactory).build();
    }

    /**
     * Recommends a medical speciality and matching available doctors from PostgreSQL
     * based on patient-entered symptoms.
     */
    public AiRecommendResponse recommendDoctors(String symptoms) {
        String cleanedSymptoms = symptoms == null ? "" : symptoms.trim();
        if (cleanedSymptoms.isEmpty()) {
            throw new AiRecommendationException(HttpStatus.BAD_REQUEST, "Please describe your symptoms.");
        }

        List<Doctor> availableDoctors = doctorRepository.findAll().stream()
                .filter(Doctor::isAvailable)
                .toList();

        if (availableDoctors.isEmpty()) {
            return new AiRecommendResponse(
                    "General physician",
                    "No doctors are currently marked as available. Please check back soon.",
                    DISCLAIMER,
                    List.of()
            );
        }

        if (geminiApiKey.isBlank()) {
            log.error("GEMINI_API_KEY is not configured on the server.");
            throw new AiRecommendationException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "AI recommendation service is currently unavailable. Please browse doctors by speciality."
            );
        }

        Map<Long, Doctor> availableDoctorsById = availableDoctors.stream()
                .filter(doc -> doc.getId() != null)
                .collect(Collectors.toMap(Doctor::getId, Function.identity(), (a, b) -> a));

        List<SafeDoctorCatalogEntry> catalog = buildSafeCatalog(availableDoctors);
        String rawGeminiText = callGemini(cleanedSymptoms, catalog);
        GeminiRecommendationPayload payload = parseGeminiPayload(rawGeminiText);

        return validateAndBuildResponse(payload, availableDoctorsById);
    }

    private List<SafeDoctorCatalogEntry> buildSafeCatalog(List<Doctor> doctors) {
        return doctors.stream()
                .map(doc -> new SafeDoctorCatalogEntry(
                        doc.getId(),
                        doc.getName(),
                        doc.getSpeciality(),
                        doc.getExperience(),
                        doc.getDegree(),
                        doc.getFees(),
                        doc.getAbout(),
                        doc.isAvailable()
                ))
                .toList();
    }

    private String callGemini(String symptoms, List<SafeDoctorCatalogEntry> catalog) {
        String catalogJson;
        try {
            catalogJson = objectMapper.writeValueAsString(catalog);
        } catch (JsonProcessingException e) {
            throw new AiRecommendationException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "Unable to prepare doctor catalog for recommendation."
            );
        }

        String userPrompt = "Patient symptoms:\n" + symptoms
                + "\n\nAvailable doctors catalog (PostgreSQL):\n" + catalogJson;

        Map<String, Object> requestBody = Map.of(
                "systemInstruction", Map.of(
                        "parts", List.of(Map.of("text", SYSTEM_PROMPT))
                ),
                "contents", List.of(
                        Map.of(
                                "role", "user",
                                "parts", List.of(Map.of("text", userPrompt))
                        )
                ),
                "generationConfig", Map.of(
                        "temperature", 0.2,
                        "responseMimeType", "application/json"
                )
        );

        String url = GEMINI_API_BASE + "/" + geminiModel + ":generateContent";
        String responseJson;
        try {
            responseJson = restClient.post()
                    .uri(url)
                    .header("x-goog-api-key", geminiApiKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(requestBody)
                    .retrieve()
                    .body(String.class);
        } catch (RestClientException ex) {
            log.error("Gemini API request failed: {}", ex.getMessage());
            throw new AiRecommendationException(
                    HttpStatus.BAD_GATEWAY,
                    "Unable to get AI recommendations right now. Please try again or browse doctors below."
            );
        }

        return extractTextFromGeminiEnvelope(responseJson);
    }

    private String extractTextFromGeminiEnvelope(String responseJson) {
        if (responseJson == null || responseJson.isBlank()) {
            throw new AiRecommendationException(
                    HttpStatus.BAD_GATEWAY,
                    "AI service returned an empty response. Please try again."
            );
        }
        try {
            JsonNode root = objectMapper.readTree(responseJson);
            JsonNode textNode = root.path("candidates").path(0).path("content").path("parts").path(0).path("text");
            if (textNode.isMissingNode() || textNode.asText().isBlank()) {
                log.warn("Gemini response missing candidate text: {}", responseJson);
                throw new AiRecommendationException(
                        HttpStatus.BAD_GATEWAY,
                        "AI service returned an unexpected response. Please try again."
                );
            }
            return textNode.asText();
        } catch (JsonProcessingException e) {
            log.warn("Failed to parse Gemini envelope JSON: {}", e.getMessage());
            throw new AiRecommendationException(
                    HttpStatus.BAD_GATEWAY,
                    "AI service returned an invalid response. Please try again."
            );
        }
    }

    private GeminiRecommendationPayload parseGeminiPayload(String rawText) {
        String cleaned = stripMarkdownCodeFences(rawText);
        try {
            GeminiRecommendationPayload payload = objectMapper.readValue(cleaned, GeminiRecommendationPayload.class);
            if (payload == null) {
                throw new AiRecommendationException(
                        HttpStatus.BAD_GATEWAY,
                        "AI service returned an empty recommendation. Please try again."
                );
            }
            return payload;
        } catch (JsonProcessingException e) {
            log.warn("Failed to parse Gemini recommendation JSON: {}", e.getMessage());
            throw new AiRecommendationException(
                    HttpStatus.BAD_GATEWAY,
                    "Unable to interpret AI recommendation. Please try again or browse doctors below."
            );
        }
    }

    /**
     * Validates every doctorId returned by Gemini against the PostgreSQL doctor map.
     * Any unknown or duplicate doctorId is ignored so Gemini can never invent a doctor.
     */
    private AiRecommendResponse validateAndBuildResponse(
            GeminiRecommendationPayload payload,
            Map<Long, Doctor> availableDoctorsById) {

        String speciality = (payload.speciality() != null && !payload.speciality().isBlank())
                ? payload.speciality().trim()
                : "General physician";

        String note = (payload.note() != null && !payload.note().isBlank())
                ? payload.note().trim()
                : null;

        List<RecommendedDoctor> validated = new ArrayList<>();
        Set<Long> seenIds = new HashSet<>();

        if (payload.recommendations() != null) {
            for (GeminiDoctorPick pick : payload.recommendations()) {
                if (validated.size() >= MAX_RECOMMENDATIONS) {
                    break;
                }
                if (pick == null || pick.doctorId() == null) {
                    continue;
                }
                Long docId = pick.doctorId();
                if (!availableDoctorsById.containsKey(docId) || !seenIds.add(docId)) {
                    log.debug("Ignoring invalid or duplicate doctorId from Gemini: {}", docId);
                    continue;
                }
                Doctor realDoctor = availableDoctorsById.get(docId);
                String reason = (pick.reason() != null && !pick.reason().isBlank())
                        ? pick.reason().trim()
                        : "Matches the recommended speciality for your symptoms.";
                validated.add(new RecommendedDoctor(DoctorResponse.from(realDoctor), reason));
            }
        }

        return new AiRecommendResponse(speciality, note, DISCLAIMER, validated);
    }

    private static String stripMarkdownCodeFences(String text) {
        String trimmed = text == null ? "" : text.trim();
        if (trimmed.startsWith("```")) {
            int firstNewline = trimmed.indexOf('\n');
            if (firstNewline != -1) {
                trimmed = trimmed.substring(firstNewline + 1);
            }
            if (trimmed.endsWith("```")) {
                trimmed = trimmed.substring(0, trimmed.length() - 3);
            }
        }
        return trimmed.trim();
    }

    private static String resolveApiKey(String configuredKey) {
        if (configuredKey != null && !configuredKey.isBlank()) {
            return configuredKey.trim();
        }
        String envKey = System.getenv("GEMINI_API_KEY");
        return envKey != null ? envKey.trim() : "";
    }

    private record SafeDoctorCatalogEntry(
            Long id,
            String name,
            String speciality,
            String experience,
            String degree,
            double fees,
            String about,
            boolean available
    ) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record GeminiRecommendationPayload(
            String speciality,
            String note,
            List<GeminiDoctorPick> recommendations
    ) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record GeminiDoctorPick(
            Long doctorId,
            String reason
    ) {}
}
