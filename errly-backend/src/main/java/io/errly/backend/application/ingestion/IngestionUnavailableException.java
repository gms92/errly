package io.errly.backend.application.ingestion;

public class IngestionUnavailableException extends RuntimeException {

    public IngestionUnavailableException(String message) {
        super(message);
    }

    public IngestionUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
