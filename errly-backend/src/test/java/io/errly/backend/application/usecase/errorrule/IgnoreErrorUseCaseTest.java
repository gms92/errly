package io.errly.backend.application.usecase.errorrule;

import io.errly.backend.domain.ErrorDocument;
import io.errly.backend.domain.ErrorRule;
import io.errly.backend.domain.ErrorRuleStatus;
import io.errly.backend.domain.port.ErrorDocumentRepositoryPort;
import io.errly.backend.domain.port.ErrorRuleRepositoryPort;
import io.errly.backend.domain.port.ProjectRepositoryPort;
import io.errly.backend.domain.Project;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

class IgnoreErrorUseCaseTest {

    ErrorDocumentRepositoryPort errorRepo;
    ErrorRuleRepositoryPort errorRuleRepo;
    ProjectRepositoryPort projectRepo;
    IgnoreErrorUseCase useCase;

    @BeforeEach
    void setUp() {
        errorRepo = mock(ErrorDocumentRepositoryPort.class);
        errorRuleRepo = mock(ErrorRuleRepositoryPort.class);
        projectRepo = mock(ProjectRepositoryPort.class);
        useCase = new IgnoreErrorUseCase(errorRepo, errorRuleRepo, projectRepo);
        when(errorRuleRepo.save(any())).thenAnswer(i -> i.getArgument(0));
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
        } catch (Exception e) { throw new RuntimeException(e); }
        return p;
    }

    @Test
    void cria_regra_ignored_para_assinatura_do_erro() {
        ErrorDocument doc = docWithClass("proj1", "java.lang.IllegalArgumentException", "/api/users");
        when(errorRepo.findById("doc1")).thenReturn(Optional.of(doc));
        when(projectRepo.findByUserId("user1")).thenReturn(List.of(projectWithId("proj1")));
        when(errorRuleRepo.findBySignature("proj1", "java.lang.IllegalArgumentException", "/api/users"))
            .thenReturn(Optional.empty());

        useCase.execute(new IgnoreErrorUseCase.Input("doc1", "user1"));

        verify(errorRuleRepo).save(argThat(rule ->
            rule.getProjectId().equals("proj1") &&
            rule.getExceptionClass().equals("java.lang.IllegalArgumentException") &&
            rule.getRequestUri().equals("/api/users") &&
            rule.getStatus() == ErrorRuleStatus.IGNORED
        ));
    }

    @Test
    void atualiza_regra_existente_para_ignored() {
        ErrorDocument doc = docWithClass("proj1", "com.app.MyException", "/api/orders");
        when(errorRepo.findById("doc1")).thenReturn(Optional.of(doc));
        when(projectRepo.findByUserId("user1")).thenReturn(List.of(projectWithId("proj1")));

        ErrorRule existing = new ErrorRule();
        existing.setProjectId("proj1");
        existing.setExceptionClass("com.app.MyException");
        existing.setRequestUri("/api/orders");
        existing.setStatus(ErrorRuleStatus.RESOLVED);

        when(errorRuleRepo.findBySignature("proj1", "com.app.MyException", "/api/orders"))
            .thenReturn(Optional.of(existing));

        useCase.execute(new IgnoreErrorUseCase.Input("doc1", "user1"));

        verify(errorRuleRepo).save(argThat(rule -> rule.getStatus() == ErrorRuleStatus.IGNORED));
    }

    @Test
    void nao_age_quando_documento_nao_encontrado() {
        when(errorRepo.findById("nope")).thenReturn(Optional.empty());
        useCase.execute(new IgnoreErrorUseCase.Input("nope", "user1"));
        verify(errorRuleRepo, never()).save(any());
    }

    @Test
    void nao_age_quando_usuario_nao_e_dono_do_projeto() {
        ErrorDocument doc = docWithClass("proj-outro", "java.lang.Exception", "/api");
        when(errorRepo.findById("doc1")).thenReturn(Optional.of(doc));
        when(projectRepo.findByUserId("user1")).thenReturn(List.of(projectWithId("proj-meu")));

        useCase.execute(new IgnoreErrorUseCase.Input("doc1", "user1"));

        verify(errorRuleRepo, never()).save(any());
    }

    @Test
    void usa_string_vazia_como_uri_quando_request_e_null() {
        ErrorDocument doc = new ErrorDocument();
        doc.setProjectId("proj1");
        doc.setExceptionClass("java.lang.RuntimeException");
        // request is null

        when(errorRepo.findById("doc1")).thenReturn(Optional.of(doc));
        when(projectRepo.findByUserId("user1")).thenReturn(List.of(projectWithId("proj1")));
        when(errorRuleRepo.findBySignature("proj1", "java.lang.RuntimeException", ""))
            .thenReturn(Optional.empty());

        useCase.execute(new IgnoreErrorUseCase.Input("doc1", "user1"));

        verify(errorRuleRepo).save(argThat(rule -> rule.getRequestUri().equals("")));
    }
}
