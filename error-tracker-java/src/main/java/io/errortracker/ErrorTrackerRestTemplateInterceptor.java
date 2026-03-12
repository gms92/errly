package io.errortracker;

import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.web.client.HttpStatusCodeException;

import java.io.IOException;

public class ErrorTrackerRestTemplateInterceptor implements ClientHttpRequestInterceptor {

    @Override
    public ClientHttpResponse intercept(HttpRequest request, byte[] body, ClientHttpRequestExecution execution)
            throws IOException {
        String method = request.getMethod().name();
        String url = request.getURI().toString();
        try {
            ClientHttpResponse response = execution.execute(request, body);
            org.springframework.http.HttpStatusCode httpStatusCode = response.getStatusCode();
            if (httpStatusCode != null && httpStatusCode.isError()) {
                throw new OutboundHttpException(method, url, httpStatusCode.value(), null);
            }
            return response;
        } catch (OutboundHttpException ex) {
            throw ex;
        } catch (HttpStatusCodeException ex) {
            throw new OutboundHttpException(method, url, ex.getStatusCode().value(), ex);
        } catch (IOException ex) {
            throw new OutboundHttpException(method, url, null, ex);
        }
    }
}
