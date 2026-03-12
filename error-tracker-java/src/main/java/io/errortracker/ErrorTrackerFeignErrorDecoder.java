package io.errortracker;

import feign.Response;
import feign.codec.ErrorDecoder;

public class ErrorTrackerFeignErrorDecoder implements ErrorDecoder {

    private final ErrorDecoder delegate = new Default();

    @Override
    public Exception decode(String methodKey, Response response) {
        String method = response.request().httpMethod().name();
        String url = response.request().url();
        int statusCode = response.status();
        Exception cause = delegate.decode(methodKey, response);
        return new OutboundHttpException(method, url, statusCode, cause);
    }
}
