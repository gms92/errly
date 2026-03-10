package io.errortracker;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class ErrorSender {

    private final String endpoint;
    private final String apiKey;
    private final HttpClient httpClient;
    private final Runnable onComplete;
    private final ObjectMapper mapper;
    private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "error-tracker-sender");
        t.setDaemon(true);
        return t;
    });

    public ErrorSender(String endpoint, String apiKey) {
        this(endpoint, apiKey, HttpClient.newHttpClient(), () -> {});
    }

    public ErrorSender(String endpoint, String apiKey, HttpClient httpClient, Runnable onComplete) {
        this.endpoint = endpoint;
        this.apiKey = apiKey;
        this.httpClient = httpClient;
        this.onComplete = onComplete;
        this.mapper = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    }

    public void sendAsync(ErrorPayload payload) {
        executor.submit(() -> {
            try {
                String json = mapper.writeValueAsString(payload);
                HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(endpoint))
                    .header("Content-Type", "application/json")
                    .header("X-API-Key", apiKey)
                    .POST(HttpRequest.BodyPublishers.ofString(json))
                    .build();
                httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            } catch (Exception e) {
                // silently ignore — never impact the client app
            } finally {
                onComplete.run();
            }
        });
    }
}
