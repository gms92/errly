package io.errly.backend.infrastructure.llm;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.errly.backend.domain.ErrorDocument;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class ErrorAnalysisPromptFactory {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private static final String CONTEXT_PREFIX = "\n\nContext:\n";

    private final LlmProperties properties;
    private final ErrorAnalysisCategoryGuesser categoryGuesser;

    public ErrorAnalysisPromptFactory(LlmProperties properties) {
        this.properties = properties;
        this.categoryGuesser = new ErrorAnalysisCategoryGuesser();
    }

    public String build(ErrorDocument error) {
        String instructions = instructions();
        int promptBudget = Math.max(0, properties.maxInputChars());
        int minimumOverhead = minimumPromptOverhead(instructions);
        if (promptBudget < minimumOverhead) {
            throw new IllegalArgumentException(
                    "errly.llm.max-input-chars is too small for the fixed prompt overhead: "
                            + promptBudget + " < " + minimumOverhead);
        }
        int stringBudget = findBestStringBudget(error, instructions, promptBudget);

        Map<String, Object> context = buildContext(error, stringBudget);
        return instructions + CONTEXT_PREFIX + toJson(context);
    }

    private String instructions() {
        return """
                You are diagnosing a backend production error for a developer.
                Always respond in English.
                Use only the provided evidence.
                Do not invent logs, code, database state, configuration, or runtime facts.
                Return strict JSON with exactly these keys:
                category, explanation, investigationPrompt, clientInputLikelyCause, clientInputNextCheck.
                category must be exactly one of:
                Client Input Error, Backend Bug, External Dependency Error, Configuration / Environment Error, Unknown / Needs Investigation.
                explanation must clearly state what the error is and why it happens based only on the provided evidence.
                If category is Client Input Error:
                - investigationPrompt must be an empty string
                - clientInputLikelyCause must briefly describe the likely invalid input pattern
                - clientInputNextCheck must briefly describe what to review next
                - do not invent exact invalid fields without evidence
                - focus on request contract, payload shape, validation rules, client-side serialization, and whether the API returns the correct client-error status
                If category is Backend Bug, focus the prompt on internal server-side logic, state handling, and the minimal code fix.
                If category is External Dependency Error, focus the prompt on upstream/downstream integration behavior, timeouts, retries, dependency contracts, and fallback handling.
                If category is Configuration / Environment Error, focus the prompt on credentials, environment variables, network access, database/service connectivity, and runtime configuration.
                If category is Unknown / Needs Investigation, keep the prompt evidence-driven and focused on narrowing the cause safely.
                For every category except Client Input Error:
                - investigationPrompt must be a strong prompt the developer can copy into another LLM to investigate and fix the error
                - clientInputLikelyCause must be an empty string
                - clientInputNextCheck must be an empty string
                """;
    }

    private int findBestStringBudget(ErrorDocument error, String instructions, int promptBudget) {
        int low = 0;
        int high = promptBudget;
        int best = 0;

        while (low <= high) {
            int mid = low + (high - low) / 2;
            String candidate = instructions + CONTEXT_PREFIX + toJson(buildContext(error, mid));
            if (candidate.length() <= promptBudget) {
                best = mid;
                low = mid + 1;
            } else {
                high = mid - 1;
            }
        }

        return best;
    }

    private int minimumPromptOverhead(String instructions) {
        Map<String, Object> skeleton = new LinkedHashMap<>();
        skeleton.put("exceptionClass", "");
        skeleton.put("message", "");
        skeleton.put("topClass", "");
        skeleton.put("topMethod", "");
        skeleton.put("topLine", 0);
        skeleton.put("stacktrace", "");
        skeleton.put("request", Map.of());
        skeleton.put("jvm", Map.of());
        skeleton.put("outboundRequestBodies", List.of());
        skeleton.put("inboundRequestBodies", List.of());
        return (instructions + CONTEXT_PREFIX + toJson(skeleton)).length();
    }

    private Map<String, Object> buildContext(ErrorDocument error, int stringBudget) {
        StringBudget budget = new StringBudget(stringBudget);
        String stacktrace = sanitizeStacktrace(error.getStacktrace(), budget, stringBudget);

        Map<String, Object> context = new LinkedHashMap<>();
        context.put("exceptionClass", sanitizeText(error.getExceptionClass(), budget));
        context.put("message", sanitizeText(error.getMessage(), budget));
        context.put("likelyCategory", categoryGuesser.guess(error));
        context.put("topClass", sanitizeText(error.getTopClass(), budget));
        context.put("topMethod", sanitizeText(error.getTopMethod(), budget));
        context.put("topLine", error.getTopLine());
        context.put("stacktrace", stacktrace);
        context.put("request", sanitizeValue(error.getRequest(), budget));
        context.put("jvm", sanitizeValue(error.getJvm(), budget));
        context.put("outboundRequestBodies", sanitizeValue(error.getOutboundRequestBodies(), budget));
        context.put("inboundRequestBodies", sanitizeValue(error.getInboundRequestBodies(), budget));
        return context;
    }

    private Object sanitizeValue(Object value, StringBudget budget) {
        if (value == null) {
            return null;
        }
        if (value instanceof String s) {
            return sanitizeText(s, budget);
        }
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> sanitized = new LinkedHashMap<>();
            map.entrySet().stream()
                    .sorted(Comparator.comparing(entry -> String.valueOf(entry.getKey())))
                    .forEach(entry -> {
                        String key = String.valueOf(entry.getKey());
                        sanitized.put(key, sanitizeValue(entry.getValue(), budget));
                    });
            return sanitized;
        }
        if (value instanceof List<?> list) {
            List<Object> sanitized = new ArrayList<>(list.size());
            for (Object item : list) {
                sanitized.add(sanitizeValue(item, budget));
            }
            return sanitized;
        }
        return value;
    }

    private String sanitizeText(String value, StringBudget budget) {
        String sanitized = safeText(value);
        return budget.consume(sanitized);
    }

    private String sanitizeStacktrace(String value, StringBudget budget, int totalBudget) {
        String sanitized = safeText(value);
        int stacktraceBudget = Math.min(budget.remaining(), Math.max(0, totalBudget / 2));
        return budget.consumeUpTo(sanitized, stacktraceBudget);
    }

    private String safeText(String value) {
        return value == null ? "" : value.trim();
    }

    private String toJson(Object value) {
        try {
            return OBJECT_MAPPER.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to serialize LLM prompt context", e);
        }
    }

    private static final class StringBudget {
        private int remaining;

        private StringBudget(int remaining) {
            this.remaining = Math.max(0, remaining);
        }

        private int remaining() {
            return remaining;
        }

        private String consume(String value) {
            return consumeUpTo(value, remaining);
        }

        private String consumeUpTo(String value, int limit) {
            if (value == null || value.isEmpty() || remaining <= 0 || limit <= 0) {
                return "";
            }

            int allowed = Math.min(Math.min(remaining, limit), value.length());
            remaining -= allowed;
            return value.substring(0, allowed);
        }
    }
}
