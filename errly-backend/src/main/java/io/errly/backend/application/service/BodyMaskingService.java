package io.errly.backend.application.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class BodyMaskingService {

    private static final String MASKED = "[MASKED]";
    private static final String NON_JSON = "[non-JSON body omitted]";

    private static final Set<String> SENSITIVE_FIELDS = Set.of(
        "password", "senha", "token", "secret", "apikey", "api_key",
        "authorization", "cpf", "cnpj", "rg", "cartao", "card",
        "cvv", "pan", "ssn", "credit_card"
    );

    private final ObjectMapper objectMapper;

    public BodyMaskingService(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public String mask(String body) {
        if (body == null) return null;
        if (body.isBlank()) return body;
        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> parsed = objectMapper.readValue(body, Map.class);
            Map<String, Object> masked = maskMap(parsed);
            return objectMapper.writeValueAsString(masked);
        } catch (Exception e) {
            return NON_JSON;
        }
    }

    public List<String> maskAll(List<String> bodies) {
        if (bodies == null) return List.of();
        return bodies.stream().map(this::mask).toList();
    }

    private Object maskValue(Object value) {
        if (value instanceof Map) {
            @SuppressWarnings("unchecked")
            Map<String, Object> nestedMap = (Map<String, Object>) value;
            return maskMap(nestedMap);
        } else if (value instanceof List) {
            @SuppressWarnings("unchecked")
            List<Object> list = (List<Object>) value;
            return list.stream().map(this::maskValue).toList();
        }
        return value;
    }

    private Map<String, Object> maskMap(Map<String, Object> map) {
        Map<String, Object> result = new LinkedHashMap<>();
        map.forEach((key, value) ->
            result.put(key, SENSITIVE_FIELDS.contains(key.toLowerCase()) ? MASKED : maskValue(value))
        );
        return result;
    }
}
