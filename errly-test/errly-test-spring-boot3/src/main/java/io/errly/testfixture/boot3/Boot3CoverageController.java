package io.errly.testfixture.boot3;

import io.errly.ErrorPayload;
import io.errly.ErrorSender;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
class Boot3CoverageController {

    private static final Logger log = LoggerFactory.getLogger(Boot3CoverageController.class);

    private final ErrorSender errorSender;
    private final Boot3AsyncService asyncService;
    private final Boot3ScheduledService scheduledService;
    private final ApplicationEventPublisher eventPublisher;
    private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "boot3-executor");
        thread.setDaemon(true);
        return thread;
    });

    Boot3CoverageController(
            ErrorSender errorSender,
            Boot3AsyncService asyncService,
            Boot3ScheduledService scheduledService,
            ApplicationEventPublisher eventPublisher) {
        this.errorSender = errorSender;
        this.asyncService = asyncService;
        this.scheduledService = scheduledService;
        this.eventPublisher = eventPublisher;
    }

    @GetMapping("/coverage/http-mvc")
    String httpMvc(@RequestParam("marker") String marker) {
        throw new IllegalStateException(marker);
    }

    @GetMapping("/coverage/manual")
    ResponseEntity<Void> manual(@RequestParam("marker") String marker) {
        errorSender.sendAsync(ErrorPayload.from(new IllegalStateException(marker)));
        return ResponseEntity.accepted().build();
    }

    @GetMapping("/coverage/uncaught-thread")
    ResponseEntity<Void> uncaughtThread(@RequestParam("marker") String marker) {
        Thread thread = new Thread(() -> {
            throw new IllegalStateException(marker);
        }, "boot3-uncaught");
        thread.start();
        return ResponseEntity.accepted().build();
    }

    @GetMapping("/coverage/async")
    ResponseEntity<Void> async(@RequestParam("marker") String marker) {
        asyncService.fail(marker);
        return ResponseEntity.accepted().build();
    }

    @GetMapping("/coverage/executor")
    ResponseEntity<Void> executor(@RequestParam("marker") String marker) {
        executor.execute(() -> { throw new IllegalStateException(marker); });
        return ResponseEntity.accepted().build();
    }

    @GetMapping("/coverage/scheduled")
    ResponseEntity<Void> scheduled(@RequestParam("marker") String marker) {
        scheduledService.arm(marker);
        return ResponseEntity.accepted().build();
    }

    @GetMapping("/coverage/logger-error")
    ResponseEntity<Void> loggerError(@RequestParam("marker") String marker) {
        log.error("logger-error scenario", new IllegalStateException(marker));
        return ResponseEntity.accepted().build();
    }

    @GetMapping("/coverage/event-listener")
    ResponseEntity<Void> eventListener(@RequestParam("marker") String marker) {
        eventPublisher.publishEvent(new Boot3CoverageEvent(marker));
        return ResponseEntity.accepted().build();
    }
}
