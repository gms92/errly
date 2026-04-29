package io.errly.testfixture.boot3;

class Boot3CoverageEvent {

    private final String marker;

    Boot3CoverageEvent(String marker) {
        this.marker = marker;
    }

    String marker() {
        return marker;
    }
}
