package io.errortracker;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.TextNode;

public class BodyMasker {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final ErrorTrackerProperties properties;

    public BodyMasker(ErrorTrackerProperties properties) {
        this.properties = properties;
    }

    public String mask(byte[] body, String contentType) {
        if (body == null || body.length == 0) return null;
        if (contentType == null || !contentType.contains("application/json")) {
            return "[non-JSON body omitted]";
        }
        try {
            JsonNode node = MAPPER.readTree(body);
            if (node instanceof ObjectNode obj) {
                for (String field : properties.getMaskFields()) {
                    if (obj.has(field)) {
                        obj.set(field, TextNode.valueOf("***"));
                    }
                }
            }
            String result = MAPPER.writeValueAsString(node);
            if (result.length() > properties.getBodyMaxChars()) {
                return result.substring(0, properties.getBodyMaxChars()) + " [truncated]";
            }
            return result;
        } catch (Exception e) {
            return "[unparseable body]";
        }
    }
}
