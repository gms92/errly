package io.errly.backend.application.usecase.dashboard;

import io.errly.backend.domain.ErrorDocument;
import io.errly.backend.domain.port.ErrorDocumentRepositoryPort;
import org.springframework.stereotype.Component;

@Component
public class GetErrorDetailUseCase {

    private final ErrorDocumentRepositoryPort errorRepo;

    public GetErrorDetailUseCase(ErrorDocumentRepositoryPort errorRepo) {
        this.errorRepo = errorRepo;
    }

    public record Input(String errorId) {}

    public record Output(ErrorDocument error) {}

    public Output execute(Input input) {
        ErrorDocument error = errorRepo.findById(input.errorId()).orElse(null);
        return new Output(error);
    }
}
