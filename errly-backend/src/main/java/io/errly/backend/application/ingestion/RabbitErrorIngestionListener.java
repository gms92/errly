package io.errly.backend.application.ingestion;

import io.errly.backend.application.usecase.ingestion.IngestErrorUseCase;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

@Component
public class RabbitErrorIngestionListener {

    private final IngestErrorUseCase ingestErrorUseCase;

    public RabbitErrorIngestionListener(IngestErrorUseCase ingestErrorUseCase) {
        this.ingestErrorUseCase = ingestErrorUseCase;
    }

    @RabbitListener(queues = "${errly.ingestion.rabbit.error-queue}")
    public void handle(ErrorIngestionMessage message) {
        ingestErrorUseCase.execute(message.toInput());
    }
}
