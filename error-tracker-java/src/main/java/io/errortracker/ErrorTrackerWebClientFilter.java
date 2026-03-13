package io.errortracker;

import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.ExchangeFilterFunction;
import org.springframework.web.reactive.function.client.ExchangeFunction;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.core.Exceptions;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;

public class ErrorTrackerWebClientFilter implements ExchangeFilterFunction {

    private final ErrorTrackerProperties properties;
    private final BodyMasker bodyMasker;

    public ErrorTrackerWebClientFilter(ErrorTrackerProperties properties, BodyMasker bodyMasker) {
        this.properties = properties;
        this.bodyMasker = bodyMasker;
    }

    @Override
    public Mono<ClientResponse> filter(ClientRequest request, ExchangeFunction next) {
        String method = request.method().name();
        String url = request.url().toString();

        String rawBody = properties.isCaptureOutboundHttpBody()
            ? (String) request.attribute("error-tracker.request-body").orElse(null)
            : null;
        final String finalBody = rawBody != null
            ? bodyMasker.mask(rawBody.getBytes(StandardCharsets.UTF_8), request.headers().getFirst("Content-Type"))
            : null;

        return next.exchange(request)
            .flatMap(response -> {
                if (response.statusCode().isError()) {
                    int statusCode = response.statusCode().value();
                    return response.releaseBody()
                        .then(Mono.error(new OutboundHttpException(method, url, statusCode, null, finalBody)));
                }
                return Mono.just(response);
            })
            .onErrorMap(
                e -> !(e instanceof OutboundHttpException) && !Exceptions.isCancel(e),
                e -> new OutboundHttpException(method, url, null, e, finalBody)
            );
    }
}
