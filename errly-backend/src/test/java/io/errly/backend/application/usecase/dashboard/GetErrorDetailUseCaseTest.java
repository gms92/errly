package io.errly.backend.application.usecase.dashboard;

import io.errly.backend.domain.ErrorDocument;
import io.errly.backend.domain.port.ErrorDocumentRepositoryPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GetErrorDetailUseCaseTest {

    ErrorDocumentRepositoryPort errorRepo;
    GetErrorDetailUseCase useCase;

    @BeforeEach
    void setUp() {
        errorRepo = mock(ErrorDocumentRepositoryPort.class);
        useCase = new GetErrorDetailUseCase(errorRepo);
    }

    @Test
    void returnsErrorWhenFound() {
        ErrorDocument doc = new ErrorDocument();
        when(errorRepo.findById("err-1")).thenReturn(Optional.of(doc));

        GetErrorDetailUseCase.Output output = useCase.execute(new GetErrorDetailUseCase.Input("err-1"));

        assertThat(output.error()).isEqualTo(doc);
    }

    @Test
    void returnsNullWhenNotFound() {
        when(errorRepo.findById("err-999")).thenReturn(Optional.empty());

        GetErrorDetailUseCase.Output output = useCase.execute(new GetErrorDetailUseCase.Input("err-999"));

        assertThat(output.error()).isNull();
    }
}
