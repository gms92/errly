package io.errly.backend.application.ingestion;

import io.errly.backend.application.usecase.ingestion.IngestErrorUseCase;
import io.errly.backend.boundaries.IngestErrorRequest;
import io.errly.backend.domain.Plan;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class RabbitErrorIngestionListenerTest {

    @Test
    void dispatchesMessageToIngestErrorUseCase() {
        IngestErrorUseCase ingestErrorUseCase = mock(IngestErrorUseCase.class);
        RabbitErrorIngestionListener listener = new RabbitErrorIngestionListener(ingestErrorUseCase);
        ErrorIngestionMessage message = new ErrorIngestionMessage(
                "proj-1",
                "user-1",
                Plan.PRO,
                new IngestErrorRequest("java.lang.IllegalStateException", "boom", "stack", "Foo", "bar", 10, null, null)
        );

        listener.handle(message);

        verify(ingestErrorUseCase).execute(new IngestErrorUseCase.Input(
                "proj-1",
                "user-1",
                Plan.PRO,
                new IngestErrorRequest("java.lang.IllegalStateException", "boom", "stack", "Foo", "bar", 10, null, null)
        ));
    }
}
