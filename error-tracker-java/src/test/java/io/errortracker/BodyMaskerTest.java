package io.errortracker;

import org.junit.jupiter.api.Test;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class BodyMaskerTest {

    ErrorTrackerProperties props(List<String> maskFields, int maxChars) {
        ErrorTrackerProperties p = new ErrorTrackerProperties();
        p.setMaskFields(maskFields);
        p.setBodyMaxChars(maxChars);
        return p;
    }

    @Test
    void nullBodyReturnsNull() {
        BodyMasker masker = new BodyMasker(props(List.of(), 2048));
        assertThat(masker.mask(null, "application/json")).isNull();
    }

    @Test
    void emptyBodyReturnsNull() {
        BodyMasker masker = new BodyMasker(props(List.of(), 2048));
        assertThat(masker.mask(new byte[0], "application/json")).isNull();
    }

    @Test
    void nonJsonContentTypeReturnsOmittedMessage() {
        BodyMasker masker = new BodyMasker(props(List.of(), 2048));
        byte[] body = "{\"key\":\"val\"}".getBytes(StandardCharsets.UTF_8);
        assertThat(masker.mask(body, "application/x-www-form-urlencoded"))
            .isEqualTo("[non-JSON body omitted]");
    }

    @Test
    void nullContentTypeReturnsOmittedMessage() {
        BodyMasker masker = new BodyMasker(props(List.of(), 2048));
        byte[] body = "{\"key\":\"val\"}".getBytes(StandardCharsets.UTF_8);
        assertThat(masker.mask(body, null)).isEqualTo("[non-JSON body omitted]");
    }

    @Test
    void invalidJsonReturnsUnparseableMessage() {
        BodyMasker masker = new BodyMasker(props(List.of(), 2048));
        byte[] body = "not json".getBytes(StandardCharsets.UTF_8);
        assertThat(masker.mask(body, "application/json")).isEqualTo("[unparseable body]");
    }

    @Test
    void masksConfiguredTopLevelFields() {
        BodyMasker masker = new BodyMasker(props(List.of("password", "token"), 2048));
        byte[] body = "{\"email\":\"a@b.com\",\"password\":\"secret123\",\"token\":\"abc\"}".getBytes(StandardCharsets.UTF_8);
        String result = masker.mask(body, "application/json");
        assertThat(result).contains("\"password\":\"***\"");
        assertThat(result).contains("\"token\":\"***\"");
        assertThat(result).contains("\"email\":\"a@b.com\"");
    }

    @Test
    void doesNotMaskUnlistedFields() {
        BodyMasker masker = new BodyMasker(props(List.of("password"), 2048));
        byte[] body = "{\"amount\":100,\"password\":\"s3cr3t\"}".getBytes(StandardCharsets.UTF_8);
        String result = masker.mask(body, "application/json");
        assertThat(result).contains("\"amount\":100");
        assertThat(result).contains("\"password\":\"***\"");
    }

    @Test
    void truncatesLongBodyAndAppendsSuffix() {
        BodyMasker masker = new BodyMasker(props(List.of(), 20));
        byte[] body = "{\"key\":\"a very long value that exceeds limit\"}".getBytes(StandardCharsets.UTF_8);
        String result = masker.mask(body, "application/json");
        assertThat(result).endsWith(" [truncated]");
        assertThat(result.replace(" [truncated]", "")).hasSize(20);
    }

    @Test
    void doesNotTruncateBodyWithinLimit() {
        BodyMasker masker = new BodyMasker(props(List.of(), 2048));
        String json = "{\"key\":\"value\"}";
        byte[] body = json.getBytes(StandardCharsets.UTF_8);
        String result = masker.mask(body, "application/json");
        assertThat(result).doesNotContain("[truncated]");
    }

    @Test
    void contentTypeWithCharsetStillMatches() {
        BodyMasker masker = new BodyMasker(props(List.of(), 2048));
        byte[] body = "{\"x\":1}".getBytes(StandardCharsets.UTF_8);
        assertThat(masker.mask(body, "application/json; charset=utf-8")).isNotEqualTo("[non-JSON body omitted]");
    }
}
