package io.errly.backend.application.ingestion;

import io.errly.backend.application.usecase.ingestion.IngestErrorUseCase;
import io.errly.backend.application.usecase.trackedmethod.IngestTrackedMethodUseCase;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

@Component
public class RabbitErrorIngestionPublisher implements IngestionCommandPublisher {

    private final RabbitTemplate rabbitTemplate;
    private final IngestTrackedMethodUseCase ingestTrackedMethodUseCase;
    private final String exchangeName;
    private final String routingKey;
    private final Duration publishConfirmTimeout;

    public RabbitErrorIngestionPublisher(
            RabbitTemplate rabbitTemplate,
            IngestTrackedMethodUseCase ingestTrackedMethodUseCase,
            @Value("${errly.ingestion.rabbit.exchange}") String exchangeName,
            @Value("${errly.ingestion.rabbit.error-routing-key}") String routingKey,
            @Value("${errly.ingestion.rabbit.publish-confirm-timeout}") Duration publishConfirmTimeout
    ) {
        this.rabbitTemplate = rabbitTemplate;
        this.ingestTrackedMethodUseCase = ingestTrackedMethodUseCase;
        this.exchangeName = exchangeName;
        this.routingKey = routingKey;
        this.publishConfirmTimeout = publishConfirmTimeout;
    }

    @Override
    public void publishError(IngestErrorUseCase.Input input) {
        CorrelationData correlationData = new CorrelationData(UUID.randomUUID().toString());
        try {
            rabbitTemplate.convertAndSend(exchangeName, routingKey, ErrorIngestionMessage.from(input), correlationData);
            CorrelationData.Confirm confirm = correlationData.getFuture()
                    .get(publishConfirmTimeout.toMillis(), TimeUnit.MILLISECONDS);
            if (confirm == null || !confirm.isAck()) {
                throw new IngestionUnavailableException("RabbitMQ did not acknowledge the error ingestion publish"
                        + (confirm != null && confirm.getReason() != null ? ": " + confirm.getReason() : ""));
            }
        } catch (AmqpException | InterruptedException | ExecutionException | TimeoutException e) {
            if (e instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            throw new IngestionUnavailableException("Failed to publish error ingestion message: " + e.getMessage(), e);
        }
    }

    @Override
    public void publishTrackedMethod(IngestTrackedMethodUseCase.Input input) {
        ingestTrackedMethodUseCase.execute(input);
    }
}
