package io.errortracker;

import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.ExchangeFilterFunction;
import org.springframework.web.reactive.function.client.ExchangeFunction;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.core.Exceptions;
import reactor.core.publisher.Mono;

public class ErrorTrackerWebClientFilter implements ExchangeFilterFunction {

    @Override
    public Mono<ClientResponse> filter(ClientRequest request, ExchangeFunction next) {
        String method = request.method().name();
        String url = request.url().toString();

        return next.exchange(request)
            .flatMap(response -> {
                if (response.statusCode().isError()) {
                    int statusCode = response.statusCode().value();
                    return response.releaseBody()
                        .then(Mono.error(new OutboundHttpException(method, url, statusCode, null)));
                }
                return Mono.just(response);
            })
            .onErrorMap(
                e -> !(e instanceof OutboundHttpException) && !Exceptions.isCancel(e),
                e -> new OutboundHttpException(method, url, null, e)
            );
    }
}
