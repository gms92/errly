package io.errly;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.aop.aspectj.annotation.AspectJProxyFactory;

import java.time.Instant;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

class ErrlyTrackAspectTest {

    public static class SampleService {
        private final AtomicReference<Instant> enteredAt = new AtomicReference<>();

        @ErrlyTrack(group = "checkout")
        public String ok() {
            enteredAt.set(Instant.now());
            return "ok";
        }

        @ErrlyTrack
        public void boom() {
            throw new IllegalStateException("fail");
        }

        @ErrlyTrack(group = "disabled")
        public String skipped() {
            return "skipped";
        }

        Instant enteredAt() {
            return enteredAt.get();
        }
    }

    @Test
    void sendsSuccessEventWithDurationGroupAndIdentity() {
        TrackedMethodSender sender = mock(TrackedMethodSender.class);
        SampleService proxy = proxied(new ErrlyProperties(), sender);

        assertThat(proxy.ok()).isEqualTo("ok");

        ArgumentCaptor<TrackedMethodPayload> captor = ArgumentCaptor.forClass(TrackedMethodPayload.class);
        verify(sender).sendAsync(captor.capture());
        TrackedMethodPayload payload = captor.getValue();
        assertThat(payload.group()).isEqualTo("checkout");
        assertThat(payload.className()).isEqualTo(SampleService.class.getName());
        assertThat(payload.methodName()).isEqualTo("ok");
        assertThat(payload.status()).isEqualTo("success");
        assertThat(payload.durationMs()).isGreaterThanOrEqualTo(0L);
        assertThat(payload.timestamp()).isNotNull();
        assertThat(payload.timestamp()).isBeforeOrEqualTo(proxy.enteredAt());
    }

    @Test
    void sendsErrorEventAndRethrowsOriginalException() {
        TrackedMethodSender sender = mock(TrackedMethodSender.class);
        SampleService proxy = proxied(new ErrlyProperties(), sender);

        assertThatThrownBy(proxy::boom)
            .isInstanceOf(IllegalStateException.class)
            .hasMessage("fail");

        ArgumentCaptor<TrackedMethodPayload> captor = ArgumentCaptor.forClass(TrackedMethodPayload.class);
        verify(sender).sendAsync(captor.capture());
        TrackedMethodPayload payload = captor.getValue();
        assertThat(payload.group()).isEmpty();
        assertThat(payload.className()).isEqualTo(SampleService.class.getName());
        assertThat(payload.methodName()).isEqualTo("boom");
        assertThat(payload.status()).isEqualTo("error");
        assertThat(payload.durationMs()).isGreaterThanOrEqualTo(0L);
    }

    @Test
    void doesNotSendWhenSdkIsDisabled() {
        TrackedMethodSender sender = mock(TrackedMethodSender.class);
        ErrlyProperties props = new ErrlyProperties();
        props.setEnabled(false);
        props.setTrackedMethodsEnabled(true);
        SampleService proxy = proxied(props, sender);

        assertThat(proxy.skipped()).isEqualTo("skipped");

        verifyNoInteractions(sender);
    }

    @Test
    void doesNotSendWhenTrackedMethodsAreDisabled() {
        TrackedMethodSender sender = mock(TrackedMethodSender.class);
        ErrlyProperties props = new ErrlyProperties();
        props.setEnabled(true);
        props.setTrackedMethodsEnabled(false);
        SampleService proxy = proxied(props, sender);

        assertThat(proxy.skipped()).isEqualTo("skipped");

        verifyNoInteractions(sender);
    }

    private SampleService proxied(ErrlyProperties props, TrackedMethodSender sender) {
        AspectJProxyFactory factory = new AspectJProxyFactory(new SampleService());
        factory.addAspect(new ErrlyTrackAspect(sender, props));
        return factory.getProxy();
    }
}
