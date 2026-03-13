package io.errortracker;

import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.web.client.HttpStatusCodeException;

import java.io.IOException;

public class ErrorTrackerRestTemplateInterceptor implements ClientHttpRequestInterceptor {

    private final ErrorTrackerProperties properties;
    private final BodyMasker bodyMasker;

    public ErrorTrackerRestTemplateInterceptor(ErrorTrackerProperties properties, BodyMasker bodyMasker) {
        this.properties = properties;
        this.bodyMasker = bodyMasker;
    }

    @Override
    public ClientHttpResponse intercept(HttpRequest request, byte[] body, ClientHttpRequestExecution execution)
            throws IOException {
        String method = request.getMethod().name();
        String url = request.getURI().toString();

        String capturedBody = null;
        if (properties.isCaptureOutboundHttpBody()) {
            org.springframework.http.HttpHeaders headers = request.getHeaders();
            String contentType = headers != null ? headers.getFirst("Content-Type") : null;
            if (contentType == null) contentType = "application/json";
            capturedBody = bodyMasker.mask(body, contentType);
        }
        final String finalBody = capturedBody;

        try {
            return execution.execute(request, body);
        } catch (OutboundHttpException ex) {
            throw new OutboundHttpException(ex.getHttpMethod(), ex.getUrl(), ex.getStatusCode(), ex.getCause(), finalBody);
        } catch (HttpStatusCodeException ex) {
            throw new OutboundHttpException(method, url, ex.getStatusCode().value(), ex, finalBody);
        } catch (IOException ex) {
            throw new OutboundHttpException(method, url, null, ex, finalBody);
        }
    }
}
