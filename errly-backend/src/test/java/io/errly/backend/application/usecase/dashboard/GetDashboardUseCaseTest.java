package io.errly.backend.application.usecase.dashboard;

import io.errly.backend.domain.ErrorDocument;
import io.errly.backend.domain.Plan;
import io.errly.backend.domain.Project;
import io.errly.backend.domain.Subscription;
import io.errly.backend.domain.User;
import io.errly.backend.domain.port.ErrorDocumentRepositoryPort;
import io.errly.backend.domain.port.ProjectRepositoryPort;
import io.errly.backend.domain.port.SubscriptionRepositoryPort;
import io.errly.backend.domain.port.UserRepositoryPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class GetDashboardUseCaseTest {

    UserRepositoryPort userRepo;
    SubscriptionRepositoryPort subscriptionRepo;
    ProjectRepositoryPort projectRepo;
    ErrorDocumentRepositoryPort errorRepo;
    GetDashboardUseCase useCase;

    @BeforeEach
    void setUp() {
        userRepo = mock(UserRepositoryPort.class);
        subscriptionRepo = mock(SubscriptionRepositoryPort.class);
        projectRepo = mock(ProjectRepositoryPort.class);
        errorRepo = mock(ErrorDocumentRepositoryPort.class);
        useCase = new GetDashboardUseCase(userRepo, subscriptionRepo, projectRepo, errorRepo);
    }

    private User userWithId(String id, String email) {
        User user = new User();
        user.setEmail(email);
        // set id via reflection since there's no setter
        try {
            var field = User.class.getDeclaredField("id");
            field.setAccessible(true);
            field.set(user, id);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        return user;
    }

    private Project projectWithId(String id) {
        Project project = new Project();
        try {
            var field = Project.class.getDeclaredField("id");
            field.setAccessible(true);
            field.set(project, id);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        return project;
    }

    private Subscription subscriptionWithPlanAndCount(String userId, Plan plan, long errorCount) {
        Subscription sub = new Subscription();
        sub.setUserId(userId);
        sub.setPlan(plan);
        sub.setErrorCountCurrentPeriod(errorCount);
        return sub;
    }

    @Test
    void returnsDashboardDataWithErrors() {
        String email = "user@example.com";
        String userId = "user-1";
        String projectId = "proj-1";

        User user = userWithId(userId, email);
        when(userRepo.findByEmail(email)).thenReturn(Optional.of(user));

        Subscription sub = subscriptionWithPlanAndCount(userId, Plan.FREE, 1000L);
        when(subscriptionRepo.findByUserId(userId)).thenReturn(Optional.of(sub));

        Project project = projectWithId(projectId);
        when(projectRepo.findByUserId(userId)).thenReturn(List.of(project));

        ErrorDocument error = new ErrorDocument();
        when(errorRepo.findByProjectIdOrderByLastSeenAtDesc(projectId)).thenReturn(List.of(error));

        GetDashboardUseCase.Output output = useCase.execute(new GetDashboardUseCase.Input(email, projectId));

        assertThat(output.subscription()).isEqualTo(sub);
        assertThat(output.planLimit()).isEqualTo(5000L);
        assertThat(output.usagePercent()).isEqualTo(20);
        assertThat(output.projects()).containsExactly(project);
        assertThat(output.errors()).containsExactly(error);
        assertThat(output.selectedProjectId()).isEqualTo(projectId);
    }

    @Test
    void selectsFirstProjectWhenProjectIdNotProvided() {
        String email = "user@example.com";
        String userId = "user-1";
        String firstProjectId = "proj-1";
        String secondProjectId = "proj-2";

        User user = userWithId(userId, email);
        when(userRepo.findByEmail(email)).thenReturn(Optional.of(user));
        when(subscriptionRepo.findByUserId(userId)).thenReturn(Optional.empty());

        Project p1 = projectWithId(firstProjectId);
        Project p2 = projectWithId(secondProjectId);
        when(projectRepo.findByUserId(userId)).thenReturn(List.of(p1, p2));

        ErrorDocument error = new ErrorDocument();
        when(errorRepo.findByProjectIdOrderByLastSeenAtDesc(firstProjectId)).thenReturn(List.of(error));

        GetDashboardUseCase.Output output = useCase.execute(new GetDashboardUseCase.Input(email, null));

        assertThat(output.selectedProjectId()).isEqualTo(firstProjectId);
        assertThat(output.errors()).containsExactly(error);
        verify(errorRepo).findByProjectIdOrderByLastSeenAtDesc(firstProjectId);
    }

    @Test
    void returnsEmptyErrorsWhenNoProjects() {
        String email = "user@example.com";
        String userId = "user-1";

        User user = userWithId(userId, email);
        when(userRepo.findByEmail(email)).thenReturn(Optional.of(user));
        when(subscriptionRepo.findByUserId(userId)).thenReturn(Optional.empty());
        when(projectRepo.findByUserId(userId)).thenReturn(List.of());

        GetDashboardUseCase.Output output = useCase.execute(new GetDashboardUseCase.Input(email, null));

        assertThat(output.errors()).isEmpty();
        assertThat(output.selectedProjectId()).isNull();
    }

    @Test
    void returnsNullSubscriptionWhenNoneFound() {
        String email = "user@example.com";
        String userId = "user-1";

        User user = userWithId(userId, email);
        when(userRepo.findByEmail(email)).thenReturn(Optional.of(user));
        when(subscriptionRepo.findByUserId(userId)).thenReturn(Optional.empty());
        when(projectRepo.findByUserId(userId)).thenReturn(List.of());

        GetDashboardUseCase.Output output = useCase.execute(new GetDashboardUseCase.Input(email, null));

        assertThat(output.subscription()).isNull();
        assertThat(output.planLimit()).isNull();
        assertThat(output.usagePercent()).isNull();
    }

    @Test
    void computesUsagePercentCorrectly() {
        String email = "user@example.com";
        String userId = "user-1";

        User user = userWithId(userId, email);
        when(userRepo.findByEmail(email)).thenReturn(Optional.of(user));

        Subscription sub = subscriptionWithPlanAndCount(userId, Plan.FREE, 2500L);
        when(subscriptionRepo.findByUserId(userId)).thenReturn(Optional.of(sub));
        when(projectRepo.findByUserId(userId)).thenReturn(List.of());

        GetDashboardUseCase.Output output = useCase.execute(new GetDashboardUseCase.Input(email, null));

        assertThat(output.usagePercent()).isEqualTo(50);
        assertThat(output.planLimit()).isEqualTo(5000L);
    }

    @Test
    void ignoresProjectIdThatDoesNotBelongToUser() {
        String email = "a@b.com";
        String userId = "user-1";
        Project ownedProject = projectWithId("proj-mine");

        User user = userWithId(userId, email);
        when(userRepo.findByEmail(email)).thenReturn(Optional.of(user));
        when(subscriptionRepo.findByUserId(userId)).thenReturn(Optional.empty());
        when(projectRepo.findByUserId(userId)).thenReturn(List.of(ownedProject));
        when(errorRepo.findByProjectIdOrderByLastSeenAtDesc("proj-mine")).thenReturn(List.of());

        // projectId pertence a outro usuário
        GetDashboardUseCase.Output output = useCase.execute(
                new GetDashboardUseCase.Input(email, "proj-other-user"));

        // deve ignorar o projectId inválido e usar o primeiro projeto do usuário
        assertThat(output.selectedProjectId()).isEqualTo("proj-mine");
    }

    @Test
    void businessPlanUsagePercentIsZero() {
        String email = "user@example.com";
        String userId = "user-1";

        User user = userWithId(userId, email);
        when(userRepo.findByEmail(email)).thenReturn(Optional.of(user));

        Subscription sub = subscriptionWithPlanAndCount(userId, Plan.BUSINESS, 999_999L);
        when(subscriptionRepo.findByUserId(userId)).thenReturn(Optional.of(sub));
        when(projectRepo.findByUserId(userId)).thenReturn(List.of());

        GetDashboardUseCase.Output output = useCase.execute(new GetDashboardUseCase.Input(email, null));

        assertThat(output.usagePercent()).isEqualTo(0);
    }
}
