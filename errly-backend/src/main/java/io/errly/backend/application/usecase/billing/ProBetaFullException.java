package io.errly.backend.application.usecase.billing;

public class ProBetaFullException extends IllegalStateException {

    public ProBetaFullException() {
        super("Pro closed beta is full");
    }
}
