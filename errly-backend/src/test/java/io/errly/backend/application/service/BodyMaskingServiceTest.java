package io.errly.backend.application.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.assertj.core.api.Assertions.assertThat;

class BodyMaskingServiceTest {

    BodyMaskingService service = new BodyMaskingService(new ObjectMapper());

    @Test
    void masks_known_sensitive_field() {
        String input = "{\"email\":\"user@example.com\",\"password\":\"abc123\"}";
        String result = service.mask(input);
        assertThat(result).contains("\"password\":\"[MASKED]\"");
        assertThat(result).contains("\"email\":\"user@example.com\"");
    }

    @Test
    void masks_cpf() {
        String input = "{\"cpf\":\"123.456.789-00\",\"name\":\"João\"}";
        String result = service.mask(input);
        assertThat(result).contains("\"cpf\":\"[MASKED]\"");
        assertThat(result).contains("\"name\":\"João\"");
    }

    @Test
    void masks_case_insensitively() {
        String input = "{\"Password\":\"secret\",\"TOKEN\":\"abc\"}";
        String result = service.mask(input);
        assertThat(result).contains("[MASKED]");
        assertThat(result).doesNotContain("secret");
        assertThat(result).doesNotContain("abc");
        assertThat(result).contains("\"Password\"");
        assertThat(result).contains("\"TOKEN\"");
    }

    @Test
    void returns_non_json_for_non_json_body() {
        String result = service.mask("form=data&password=123");
        assertThat(result).isEqualTo("[non-JSON body omitted]");
    }

    @Test
    void handles_null() {
        assertThat(service.mask(null)).isNull();
    }

    @Test
    void handles_blank() {
        assertThat(service.mask("")).isEqualTo("");
    }

    @Test
    void maskAll_masks_each_body_in_list() {
        List<String> bodies = List.of(
            "{\"password\":\"x\"}",
            "{\"token\":\"y\"}",
            "{\"name\":\"João\"}"
        );
        List<String> result = service.maskAll(bodies);
        assertThat(result.get(0)).contains("[MASKED]");
        assertThat(result.get(1)).contains("[MASKED]");
        assertThat(result.get(2)).contains("João");
    }

    @Test
    void maskAll_with_null_list_returns_empty() {
        assertThat(service.maskAll(null)).isEmpty();
    }

    @Test
    void masks_sensitive_fields_in_nested_objects() {
        String input = "{\"user\":{\"cpf\":\"123.456.789-00\",\"name\":\"João\"}}";
        String result = service.mask(input);
        assertThat(result).contains("[MASKED]");
        assertThat(result).doesNotContain("123.456.789-00");
        assertThat(result).contains("João");
    }

    @Test
    void preserves_non_sensitive_fields_with_null_values() {
        String input = "{\"name\":null,\"password\":\"secret\"}";
        String result = service.mask(input);
        assertThat(result).contains("\"name\":null");
        assertThat(result).contains("\"password\":\"[MASKED]\"");
        assertThat(result).doesNotContain("secret");
    }
}
