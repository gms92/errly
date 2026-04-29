package io.errly.testfixture.boot2;

class Boot2CoverageEvent {

    private final String marker;

    Boot2CoverageEvent(String marker) {
        this.marker = marker;
    }

    String marker() {
        return marker;
    }
}
