package io.errly.testharness;

public enum CaptureChannel {
    HTTP_MVC("http_mvc"),
    MANUAL_CAPTURE("manual_capture"),
    UNCAUGHT_THREAD("uncaught_thread"),
    ASYNC("async"),
    EXECUTOR("executor"),
    SCHEDULED("scheduled"),
    LOGGER_ERROR("logger_error"),
    EVENT_LISTENER("event_listener"),
    KAFKA_CONSUMER("kafka_consumer");

    private final String key;

    CaptureChannel(String key) {
        this.key = key;
    }

    public String key() {
        return key;
    }
}
