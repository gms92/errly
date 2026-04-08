package io.errly.backend.application.usecase.errorrule;

import io.errly.backend.domain.ErrorDocument;
import io.errly.backend.domain.ErrorRule;
import io.errly.backend.domain.ErrorRuleStatus;
import io.errly.backend.domain.Project;
import io.errly.backend.domain.port.ErrorDocumentRepositoryPort;
import io.errly.backend.domain.port.ErrorRuleRepositoryPort;
import io.errly.backend.domain.port.ProjectRepositoryPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

class ResolveErrorUseCaseTest {

    ErrorDocumentRepositoryPort errorRepo;
    ErrorRuleRepositoryPort errorRuleRepo;
    ProjectRepositoryPort projectRepo;
    ResolveErrorUseCase useCase;

    @BeforeEach
    void setUp() {
        errorRepo = mock(ErrorDocumentRepositoryPort.class);
        errorRuleRepo = mock(ErrorRuleRepositoryPort.class);
        projectRepo = mock(ProjectRepositoryPort.class);
        useCase = new ResolveErrorUseCase(errorRepo, errorRuleRepo, projectRepo);
        when(errorRuleRepo.save(any())).thenAnswer(i -> i.getArgument(0));
    }

    private Project projectWithId(String id) {
        Project p = new Project();
        try {
            var f = Project.class.getDeclaredField("id");
            f.setAccessible(true);
            f.set(p, id);
        } catch (Exception e) { throw new RuntimeException(e); }
        return p;
    }

    @Test
    void cria_regra_resolved_para_assinatura_do_erro() {
        ErrorDocument doc = new ErrorDocument();
        doc.setProjectId("proj1");
        doc.setExceptionClass("com.app.PaymentException");
        doc.setRequest(Map.of("endpoint", "/api/payments"));

        when(errorRepo.findById("doc1")).thenReturn(Optional.of(doc));
        when(projectRepo.findByUserId("user1")).thenReturn(List.of(projectWithId("proj1")));
        when(errorRuleRepo.findBySignature("proj1", "com.app.PaymentException", "/api/payments"))
            .thenReturn(Optional.empty());

        useCase.execute(new ResolveErrorUseCase.Input("doc1", "user1"));

        verify(errorRuleRepo).save(argThat(rule ->
            rule.getProjectId().equals("proj1") &&
            rule.getExceptionClass().equals("com.app.PaymentException") &&
            rule.getRequestUri().equals("/api/payments") &&
            rule.getStatus() == ErrorRuleStatus.RESOLVED
        ));
    }

    @Test
    void nao_age_quando_usuario_nao_e_dono_do_projeto() {
        ErrorDocument doc = new ErrorDocument();
        doc.setProjectId("proj-outro");
        doc.setExceptionClass("java.lang.Exception");

        when(errorRepo.findById("doc1")).thenReturn(Optional.of(doc));
        when(projectRepo.findByUserId("user1")).thenReturn(List.of(projectWithId("proj-meu")));

        useCase.execute(new ResolveErrorUseCase.Input("doc1", "user1"));

        verify(errorRuleRepo, never()).save(any());
    }

    @Test
    void nao_age_quando_documento_nao_encontrado() {
        when(errorRepo.findById("nope")).thenReturn(Optional.empty());
        useCase.execute(new ResolveErrorUseCase.Input("nope", "user1"));
        verify(errorRuleRepo, never()).save(any());
    }
}
