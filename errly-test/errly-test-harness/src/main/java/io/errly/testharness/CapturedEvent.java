package io.errly.testharness;

public final class CapturedEvent {

    private final String body;

    public CapturedEvent(String body) {
        this.body = body;
    }

    public String body() {
        return body;
    }

    public String getBody() {
        return body;
    }

    public boolean containsMarker(String marker) {
        return body != null && body.contains(marker);
    }
}
