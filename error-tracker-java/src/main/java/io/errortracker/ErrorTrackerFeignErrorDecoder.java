package io.errortracker;

import feign.Response;
import feign.codec.ErrorDecoder;

import java.util.Collection;
import java.util.Map;

public class ErrorTrackerFeignErrorDecoder implements ErrorDecoder {

    private final ErrorDecoder delegate = new Default();
    private final ErrorTrackerProperties properties;
    private final BodyMasker bodyMasker;

    public ErrorTrackerFeignErrorDecoder(ErrorTrackerProperties properties, BodyMasker bodyMasker) {
        this.properties = properties;
        this.bodyMasker = bodyMasker;
    }

    @Override
    public Exception decode(String methodKey, Response response) {
        String method = response.request().httpMethod().name();
        String url = response.request().url();
        int statusCode = response.status();
        Exception cause = delegate.decode(methodKey, response);

        String capturedBody = null;
        if (properties.isCaptureOutboundHttpBody()) {
            byte[] body = response.request().body();
            String contentType = firstHeader(response.request().headers(), "Content-Type");
            capturedBody = bodyMasker.mask(body, contentType);
        }
        return new OutboundHttpException(method, url, statusCode, cause, capturedBody);
    }

    private String firstHeader(Map<String, Collection<String>> headers, String name) {
        Collection<String> vals = headers.get(name);
        return (vals != null && !vals.isEmpty()) ? vals.iterator().next() : null;
    }
}
