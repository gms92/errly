package io.errly.backend.application.ingestion;

import io.errly.backend.application.usecase.ingestion.IngestErrorUseCase;
import io.errly.backend.application.usecase.trackedmethod.IngestTrackedMethodUseCase;
import io.errly.backend.boundaries.IngestErrorRequest;
import io.errly.backend.domain.Plan;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import java.time.Duration;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class RabbitErrorIngestionPublisherTest {

    @Test
    void publishesErrorMessageAndWaitsForBrokerConfirm() throws Exception {
        RabbitTemplate rabbitTemplate = mock(RabbitTemplate.class);
        IngestTrackedMethodUseCase trackedMethodUseCase = mock(IngestTrackedMethodUseCase.class);
        RabbitErrorIngestionPublisher publisher = new RabbitErrorIngestionPublisher(
                rabbitTemplate,
                trackedMethodUseCase,
                "errly.ingestion",
                "ingestion.error",
                Duration.ofSeconds(2)
        );
        IngestErrorUseCase.Input input = new IngestErrorUseCase.Input(
                "proj-1",
                "user-1",
                Plan.PRO,
                new IngestErrorRequest("java.lang.IllegalStateException", "boom", "stack", "Foo", "bar", 10, null, null)
        );

        doAnswer(invocation -> {
            CorrelationData correlationData = invocation.getArgument(3);
            correlationData.getFuture().complete(new CorrelationData.Confirm(true, null));
            return null;
        }).when(rabbitTemplate).convertAndSend(eq("errly.ingestion"), eq("ingestion.error"), any(ErrorIngestionMessage.class), any(CorrelationData.class));

        publisher.publishError(input);

        verify(rabbitTemplate).convertAndSend(eq("errly.ingestion"), eq("ingestion.error"), any(ErrorIngestionMessage.class), any(CorrelationData.class));
    }

    @Test
    void throwsIngestionUnavailableWhenPublishFails() {
        RabbitTemplate rabbitTemplate = mock(RabbitTemplate.class);
        IngestTrackedMethodUseCase trackedMethodUseCase = mock(IngestTrackedMethodUseCase.class);
        RabbitErrorIngestionPublisher publisher = new RabbitErrorIngestionPublisher(
                rabbitTemplate,
                trackedMethodUseCase,
                "errly.ingestion",
                "ingestion.error",
                Duration.ofSeconds(2)
        );
        IngestErrorUseCase.Input input = new IngestErrorUseCase.Input(
                "proj-1",
                "user-1",
                Plan.PRO,
                new IngestErrorRequest("java.lang.IllegalStateException", "boom", "stack", "Foo", "bar", 10, null, null)
        );

        doThrow(new AmqpException("broker unavailable") { }).when(rabbitTemplate)
                .convertAndSend(eq("errly.ingestion"), eq("ingestion.error"), any(ErrorIngestionMessage.class), any(CorrelationData.class));

        assertThatThrownBy(() -> publisher.publishError(input))
                .isInstanceOf(IngestionUnavailableException.class)
                .hasMessageContaining("broker unavailable");
    }

    @Test
    void throwsIngestionUnavailableWhenBrokerNacksPublish() {
        RabbitTemplate rabbitTemplate = mock(RabbitTemplate.class);
        IngestTrackedMethodUseCase trackedMethodUseCase = mock(IngestTrackedMethodUseCase.class);
        RabbitErrorIngestionPublisher publisher = new RabbitErrorIngestionPublisher(
                rabbitTemplate,
                trackedMethodUseCase,
                "errly.ingestion",
                "ingestion.error",
                Duration.ofSeconds(2)
        );
        IngestErrorUseCase.Input input = new IngestErrorUseCase.Input(
                "proj-1",
                "user-1",
                Plan.PRO,
                new IngestErrorRequest("java.lang.IllegalStateException", "boom", "stack", "Foo", "bar", 10, null, null)
        );

        doAnswer(invocation -> {
            CorrelationData correlationData = invocation.getArgument(3);
            correlationData.getFuture().complete(new CorrelationData.Confirm(false, "nack"));
            return null;
        }).when(rabbitTemplate).convertAndSend(eq("errly.ingestion"), eq("ingestion.error"), any(ErrorIngestionMessage.class), any(CorrelationData.class));

        assertThatThrownBy(() -> publisher.publishError(input))
                .isInstanceOf(IngestionUnavailableException.class)
                .hasMessageContaining("nack");
    }
}
