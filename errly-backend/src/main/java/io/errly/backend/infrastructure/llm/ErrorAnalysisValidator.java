package io.errly.backend.infrastructure.llm;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.errly.backend.domain.ErrorAnalysisCategories;
import io.errly.backend.domain.ErrorAnalysisResult;

import java.io.IOException;
import java.util.HashSet;
import java.util.Set;

public class ErrorAnalysisValidator {

    private static final Set<String> ALLOWED_FIELDS = Set.of(
            "category",
            "explanation",
            "investigationPrompt",
            "clientInputLikelyCause",
            "clientInputNextCheck"
    );

    private final ObjectMapper objectMapper;

    public ErrorAnalysisValidator(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public ErrorAnalysisResult parse(String json) {
        JsonNode root = read(json);
        requireObject(root);
        rejectUnknownFields(root);

        String category = requireCategory(root, "category");
        String explanation = requireText(root, "explanation");
        String investigationPrompt = optionalText(root, "investigationPrompt");
        String clientInputLikelyCause = optionalText(root, "clientInputLikelyCause");
        String clientInputNextCheck = optionalText(root, "clientInputNextCheck");

        if (ErrorAnalysisCategories.CLIENT_INPUT_ERROR.equals(category)) {
            if (clientInputLikelyCause == null || clientInputNextCheck == null) {
                throw new IllegalArgumentException("LLM response is missing client input guidance");
            }
            investigationPrompt = null;
        } else {
            if (investigationPrompt == null) {
                throw new IllegalArgumentException("LLM response is missing or invalid field: investigationPrompt");
            }
            clientInputLikelyCause = null;
            clientInputNextCheck = null;
        }

        return ErrorAnalysisResult.completed(
                category,
                explanation,
                investigationPrompt,
                clientInputLikelyCause,
                clientInputNextCheck,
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

    private String optionalText(JsonNode root, String field) {
        JsonNode node = root.get(field);
        if (node == null || node.isNull() || !node.isTextual()) {
            throw new IllegalArgumentException("LLM response is missing or invalid field: " + field);
        }
        String value = node.asText();
        return value == null || value.isBlank() ? null : value;
    }

    private String requireCategory(JsonNode root, String field) {
        String category = requireText(root, field);
        if (!ErrorAnalysisCategories.ALL.contains(category)) {
            throw new IllegalArgumentException("LLM response has invalid category: " + category);
        }
        return category;
    }
}
