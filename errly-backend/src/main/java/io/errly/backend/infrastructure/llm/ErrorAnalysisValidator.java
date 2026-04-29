package io.errly.backend.infrastructure.llm;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.errly.backend.domain.ErrorAnalysisResult;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class ErrorAnalysisValidator {

    private static final Set<String> ALLOWED_FIELDS = Set.of(
            "summary",
            "probableRootCause",
            "alternativeHypotheses",
            "observedEvidence",
            "validationSteps",
            "suggestedFix",
            "confidence"
    );
    private static final Set<String> ALLOWED_CONFIDENCE = Set.of("high", "medium", "low");

    private final ObjectMapper objectMapper;

    public ErrorAnalysisValidator(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public ErrorAnalysisResult parse(String json) {
        JsonNode root = read(json);
        requireObject(root);
        rejectUnknownFields(root);

        String summary = requireText(root, "summary");
        String probableRootCause = requireText(root, "probableRootCause");
        List<String> alternativeHypotheses = requireStringArray(root, "alternativeHypotheses");
        List<String> observedEvidence = requireStringArray(root, "observedEvidence");
        List<String> validationSteps = requireStringArray(root, "validationSteps");
        List<String> suggestedFix = requireStringArray(root, "suggestedFix");
        String confidence = requireConfidence(root, "confidence");

        return ErrorAnalysisResult.completed(
                summary,
                probableRootCause,
                alternativeHypotheses,
                observedEvidence,
                validationSteps,
                suggestedFix,
                confidence,
                null,
                null
        );
    }

    private JsonNode read(String json) {
        try {
            return objectMapper.readTree(json);
        } catch (IOException e) {
            throw new IllegalArgumentException("Invalid JSON response from LLM", e);
        }
    }

    private void requireObject(JsonNode root) {
        if (root == null || !root.isObject()) {
            throw new IllegalArgumentException("LLM response must be a JSON object");
        }
    }

    private void rejectUnknownFields(JsonNode root) {
        Set<String> unknown = new HashSet<>();
        root.fieldNames().forEachRemaining(name -> {
            if (!ALLOWED_FIELDS.contains(name)) {
                unknown.add(name);
            }
        });
        if (!unknown.isEmpty()) {
            throw new IllegalArgumentException("LLM response contains unknown fields: " + String.join(", ", unknown));
        }
    }

    private String requireText(JsonNode root, String field) {
        JsonNode node = root.get(field);
        if (node == null || node.isNull() || !node.isTextual() || node.asText().isBlank()) {
            throw new IllegalArgumentException("LLM response is missing or invalid field: " + field);
        }
        return node.asText();
    }

    private List<String> requireStringArray(JsonNode root, String field) {
        JsonNode node = root.get(field);
        if (node == null || node.isNull() || !node.isArray()) {
            throw new IllegalArgumentException("LLM response is missing or invalid field: " + field);
        }

        List<String> values = new ArrayList<>(node.size());
        for (JsonNode item : node) {
            if (item == null || !item.isTextual()) {
                throw new IllegalArgumentException("LLM response field must contain only strings: " + field);
            }
            String trimmed = item.asText().trim();
            if (trimmed.isEmpty()) {
                throw new IllegalArgumentException("LLM response field must not contain blank strings: " + field);
            }
            values.add(trimmed);
        }
        return values;
    }

    private String requireConfidence(JsonNode root, String field) {
        String confidence = requireText(root, field);
        if (!ALLOWED_CONFIDENCE.contains(confidence)) {
            throw new IllegalArgumentException("LLM response has invalid confidence: " + confidence);
        }
        return confidence;
    }
}
