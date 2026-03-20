package io.errortracker;

import org.springframework.http.client.ClientHttpResponse;
import org.springframework.web.client.DefaultResponseErrorHandler;

import java.io.IOException;
import java.net.URI;
import org.springframework.http.HttpMethod;

public class ErrorTrackerResponseErrorHandler extends DefaultResponseErrorHandler {

    @Override
    public void handleError(URI url, HttpMethod method, ClientHttpResponse response) throws IOException {
        int statusCode = response.getStatusCode().value();
        String capturedBody = OutboundBodyHolder.get();
        OutboundBodyHolder.clear();
        try {
            super.handleError(url, method, response);
        } catch (Exception ex) {
            throw new OutboundHttpException(method.name(), url.toString(), statusCode, ex, capturedBody);
        }
    }
}
