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

import static org.mockito.Mockito.*;

class ReopenIgnoredErrorUseCaseTest {

    ErrorDocumentRepositoryPort errorRepo;
    ErrorRuleRepositoryPort errorRuleRepo;
    ProjectRepositoryPort projectRepo;
    ReopenIgnoredErrorUseCase useCase;

    @BeforeEach
    void setUp() {
        errorRepo = mock(ErrorDocumentRepositoryPort.class);
        errorRuleRepo = mock(ErrorRuleRepositoryPort.class);
        projectRepo = mock(ProjectRepositoryPort.class);
        useCase = new ReopenIgnoredErrorUseCase(errorRepo, errorRuleRepo, projectRepo);
    }

    private ErrorDocument docWithClass(String projectId, String exceptionClass, String uri) {
        ErrorDocument doc = new ErrorDocument();
        doc.setProjectId(projectId);
        doc.setExceptionClass(exceptionClass);
        if (uri != null) doc.setRequest(Map.of("endpoint", uri));
        return doc;
    }

    private Project projectWithId(String id) {
        Project p = new Project();
        try {
            var f = Project.class.getDeclaredField("id");
            f.setAccessible(true);
            f.set(p, id);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        return p;
    }

    @Test
    void remove_regra_ignored_para_reabrir_erro_no_dashboard() {
        ErrorDocument doc = docWithClass("proj1", "java.lang.IllegalArgumentException", "/api/users");
        ErrorRule existing = new ErrorRule();
        existing.setId("rule-1");
        existing.setStatus(ErrorRuleStatus.IGNORED);

        when(errorRepo.findById("doc1")).thenReturn(Optional.of(doc));
        when(projectRepo.findByUserId("user1")).thenReturn(List.of(projectWithId("proj1")));
        when(errorRuleRepo.findBySignature("proj1", "java.lang.IllegalArgumentException", "/api/users"))
                .thenReturn(Optional.of(existing));

        useCase.execute(new ReopenIgnoredErrorUseCase.Input("doc1", "user1"));

        verify(errorRuleRepo).deleteById("rule-1");
    }

    @Test
    void nao_remove_regra_quando_status_nao_for_ignored() {
        ErrorDocument doc = docWithClass("proj1", "com.app.MyException", "/api/orders");
        ErrorRule existing = new ErrorRule();
        existing.setId("rule-2");
        existing.setStatus(ErrorRuleStatus.RESOLVED);

        when(errorRepo.findById("doc1")).thenReturn(Optional.of(doc));
        when(projectRepo.findByUserId("user1")).thenReturn(List.of(projectWithId("proj1")));
        when(errorRuleRepo.findBySignature("proj1", "com.app.MyException", "/api/orders"))
                .thenReturn(Optional.of(existing));

        useCase.execute(new ReopenIgnoredErrorUseCase.Input("doc1", "user1"));

        verify(errorRuleRepo, never()).deleteById(any());
    }

    @Test
    void nao_age_quando_documento_nao_encontrado() {
        when(errorRepo.findById("nope")).thenReturn(Optional.empty());

        useCase.execute(new ReopenIgnoredErrorUseCase.Input("nope", "user1"));

        verify(errorRuleRepo, never()).deleteById(any());
    }

    @Test
    void nao_age_quando_usuario_nao_e_dono_do_projeto() {
        ErrorDocument doc = docWithClass("proj-outro", "java.lang.Exception", "/api");
        when(errorRepo.findById("doc1")).thenReturn(Optional.of(doc));
        when(projectRepo.findByUserId("user1")).thenReturn(List.of(projectWithId("proj-meu")));

        useCase.execute(new ReopenIgnoredErrorUseCase.Input("doc1", "user1"));

        verify(errorRuleRepo, never()).deleteById(any());
    }

    @Test
    void usa_string_vazia_como_uri_quando_request_e_null() {
        ErrorDocument doc = new ErrorDocument();
        doc.setProjectId("proj1");
        doc.setExceptionClass("java.lang.RuntimeException");
        ErrorRule existing = new ErrorRule();
        existing.setId("rule-3");
        existing.setStatus(ErrorRuleStatus.IGNORED);

        when(errorRepo.findById("doc1")).thenReturn(Optional.of(doc));
        when(projectRepo.findByUserId("user1")).thenReturn(List.of(projectWithId("proj1")));
        when(errorRuleRepo.findBySignature("proj1", "java.lang.RuntimeException", ""))
                .thenReturn(Optional.of(existing));

        useCase.execute(new ReopenIgnoredErrorUseCase.Input("doc1", "user1"));

        verify(errorRuleRepo).deleteById("rule-3");
    }
}
