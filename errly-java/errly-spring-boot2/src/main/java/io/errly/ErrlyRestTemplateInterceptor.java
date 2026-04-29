package io.errly;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.web.client.HttpStatusCodeException;

import java.io.IOException;
import java.io.InputStream;

public class ErrlyRestTemplateInterceptor implements ClientHttpRequestInterceptor {

    private final ErrlyProperties properties;
    private final BodyMasker bodyMasker;

    public ErrlyRestTemplateInterceptor(ErrlyProperties properties, BodyMasker bodyMasker) {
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
            HttpHeaders headers = request.getHeaders();
            String contentType = headers != null ? headers.getFirst("Content-Type") : null;
            if (contentType == null) contentType = "application/json";
            capturedBody = bodyMasker.mask(body, contentType);
        }
        final String finalBody = capturedBody;
        OutboundBodyHolder.set(finalBody);

        try {
            ClientHttpResponse response = execution.execute(request, body);
            // Wrap response so ThreadLocal is cleared after RestTemplate reads it (covers 2xx path)
            return new ClearingResponseWrapper(response);
        } catch (OutboundHttpException ex) {
            OutboundBodyHolder.clear();
            throw new OutboundHttpException(ex.getHttpMethod(), ex.getUrl(), ex.getStatusCode(), ex.getCause(), finalBody);
        } catch (HttpStatusCodeException ex) {
            OutboundBodyHolder.clear();
            throw new OutboundHttpException(method, url, ex.getStatusCode().value(), ex, finalBody);
        } catch (IOException ex) {
            OutboundBodyHolder.clear();
            throw new OutboundHttpException(method, url, null, ex, finalBody);
        }
    }

    private static class ClearingResponseWrapper implements ClientHttpResponse {
        private final ClientHttpResponse delegate;

        ClearingResponseWrapper(ClientHttpResponse delegate) {
            this.delegate = delegate;
        }

        @Override public int getRawStatusCode() throws IOException { return delegate.getRawStatusCode(); }
        @Override public HttpStatus getStatusCode() throws IOException { return delegate.getStatusCode(); }
        @Override public String getStatusText() throws IOException { return delegate.getStatusText(); }
        @Override public HttpHeaders getHeaders() { return delegate.getHeaders(); }
        @Override public InputStream getBody() throws IOException { return delegate.getBody(); }

        @Override
        public void close() {
            OutboundBodyHolder.clear();
            delegate.close();
        }
    }
}
