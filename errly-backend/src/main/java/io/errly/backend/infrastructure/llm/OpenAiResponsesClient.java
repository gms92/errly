package io.errly.backend.infrastructure.llm;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestTemplate;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class OpenAiResponsesClient {

    private final RestTemplate restTemplate;
    private final LlmProperties properties;
    private final ObjectMapper objectMapper;

    public OpenAiResponsesClient(RestTemplate restTemplate, LlmProperties properties, ObjectMapper objectMapper) {
        this.restTemplate = restTemplate;
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    public String createResponse(String prompt) {
        ResponseEntity<String> response = restTemplate.postForEntity(
                responsesUrl(),
                new HttpEntity<>(requestBody(prompt), headers()),
                String.class
        );
        String body = response.getBody();
        if (body == null || body.isBlank()) {
            throw new IllegalStateException("OpenAI Responses API returned an empty body");
        }
        return extractOutputText(body);
    }

    private String responsesUrl() {
        return trimTrailingSlash(properties.baseUrl()) + "/responses";
    }

    private HttpHeaders headers() {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(properties.apiKey());
        return headers;
    }

    private Map<String, Object> requestBody(String prompt) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", properties.model());
        body.put("input", prompt);
        body.put("text", Map.of(
                "format", Map.of(
                        "type", "json_schema",
                        "name", "error_analysis",
                        "strict", true,
                        "schema", Map.of(
                                "type", "object",
                                "additionalProperties", false,
                                "properties", Map.of(
                                        "summary", Map.of("type", "string"),
                                        "probableRootCause", Map.of("type", "string"),
                                        "alternativeHypotheses", Map.of(
                                                "type", "array",
                                                "items", Map.of("type", "string")
                                        ),
                                        "observedEvidence", Map.of(
                                                "type", "array",
                                                "items", Map.of("type", "string")
                                        ),
                                        "validationSteps", Map.of(
                                                "type", "array",
                                                "items", Map.of("type", "string")
                                        ),
                                        "suggestedFix", Map.of(
                                                "type", "array",
                                                "items", Map.of("type", "string")
                                        ),
                                        "confidence", Map.of(
                                                "type", "string",
                                                "enum", List.of("high", "medium", "low")
                                        )
                                ),
                                "required", List.of(
                                        "summary",
                                        "probableRootCause",
                                        "alternativeHypotheses",
                                        "observedEvidence",
                                        "validationSteps",
                                        "suggestedFix",
                                        "confidence"
                                )
                        )
                )
        ));
        return body;
    }

    private String extractOutputText(String body) {
        JsonNode root;
        try {
            root = objectMapper.readTree(body);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to parse OpenAI Responses API body", e);
        }

        String providerFailure = detectProviderFailure(root);
        if (providerFailure != null) {
            throw new IllegalStateException(providerFailure);
        }

        String direct = textValue(root.get("output_text"));
        if (direct != null) {
            return direct;
        }
        String nested = findOutputText(root);
        if (nested != null) {
            return nested;
        }
        throw new IllegalStateException("OpenAI Responses API response did not include output text");
    }

    private String detectProviderFailure(JsonNode root) {
        if (root == null) {
            return null;
        }

        JsonNode error = root.get("error");
        if (error != null && !error.isNull()) {
            return buildErrorMessage("provider error", error);
        }

        String status = textValue(root.get("status"));
        if ("incomplete".equals(status)) {
            JsonNode incompleteDetails = root.get("incomplete_details");
            return buildStatusMessage("response incomplete", incompleteDetails);
        }

        String refusal = findRefusal(root);
        if (refusal != null) {
            return "OpenAI Responses API response refused output: " + refusal;
        }

        return null;
    }

    private String buildErrorMessage(String prefix, JsonNode node) {
        String code = textValue(node.get("code"));
        String message = textValue(node.get("message"));
        if (code != null && message != null) {
            return "OpenAI Responses API returned " + prefix + ": " + code + " - " + message;
        }
        if (message != null) {
            return "OpenAI Responses API returned " + prefix + ": " + message;
        }
        if (code != null) {
            return "OpenAI Responses API returned " + prefix + ": " + code;
        }
        return "OpenAI Responses API returned " + prefix;
    }

    private String buildStatusMessage(String prefix, JsonNode node) {
        String reason = null;
        if (node != null) {
            reason = textValue(node.get("reason"));
            if (reason == null) {
                reason = textValue(node.get("type"));
            }
        }
        if (reason != null) {
            return "OpenAI Responses API returned " + prefix + ": " + reason;
        }
        return "OpenAI Responses API returned " + prefix;
    }

    private String findRefusal(JsonNode node) {
        if (node == null) {
            return null;
        }
        if (node.isObject()) {
            String type = textValue(node.get("type"));
            if ("refusal".equals(type)) {
                String refusal = textValue(node.get("refusal"));
                if (refusal != null) {
                    return refusal;
                }
                String message = textValue(node.get("message"));
                if (message != null) {
                    return message;
                }
                return "refusal";
            }
            String refusal = textValue(node.get("refusal"));
            if (refusal != null) {
                return refusal;
            }
            for (JsonNode child : node) {
                String found = findRefusal(child);
                if (found != null) {
                    return found;
                }
            }
        } else if (node.isArray()) {
            for (JsonNode child : node) {
                String found = findRefusal(child);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private String findOutputText(JsonNode node) {
        if (node == null) {
            return null;
        }
        if (node.isObject()) {
            String type = node.path("type").asText(null);
            if ("output_text".equals(type)) {
                String text = textValue(node.get("text"));
                if (text != null) {
                    return text;
                }
            }
            for (JsonNode child : node) {
                String found = findOutputText(child);
                if (found != null) {
                    return found;
                }
            }
            return null;
        }
        if (node.isArray()) {
            for (JsonNode child : node) {
                String found = findOutputText(child);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private String textValue(JsonNode node) {
        if (node == null || !node.isTextual()) {
            return null;
        }
        String value = node.asText().trim();
        return value.isEmpty() ? null : value;
    }

    private String trimTrailingSlash(String value) {
        if (value == null || value.isBlank()) {
            return "";
        }
        int end = value.length();
        while (end > 0 && value.charAt(end - 1) == '/') {
            end--;
        }
        return value.substring(0, end);
    }
}
