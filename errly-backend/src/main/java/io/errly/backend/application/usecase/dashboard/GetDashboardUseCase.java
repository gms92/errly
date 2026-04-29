package io.errly.backend.application.usecase.dashboard;

import io.errly.backend.domain.ErrorDocument;
import io.errly.backend.domain.ErrorRule;
import io.errly.backend.domain.Plan;
import io.errly.backend.domain.PlanLimits;
import io.errly.backend.domain.Project;
import io.errly.backend.domain.Subscription;
import io.errly.backend.domain.TrackedMethodDocument;
import io.errly.backend.domain.port.ErrorDocumentRepositoryPort;
import io.errly.backend.domain.port.ErrorRuleRepositoryPort;
import io.errly.backend.domain.port.ProjectRepositoryPort;
import io.errly.backend.domain.port.TrackedMethodRepositoryPort;
import io.errly.backend.domain.port.SubscriptionRepositoryPort;
import io.errly.backend.domain.port.UserRepositoryPort;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Component
public class GetDashboardUseCase {

    private final UserRepositoryPort userRepo;
    private final SubscriptionRepositoryPort subscriptionRepo;
    private final ProjectRepositoryPort projectRepo;
    private final ErrorDocumentRepositoryPort errorRepo;
    private final ErrorRuleRepositoryPort errorRuleRepo;
    private final TrackedMethodRepositoryPort trackedMethodRepo;

    public GetDashboardUseCase(UserRepositoryPort userRepo,
                               SubscriptionRepositoryPort subscriptionRepo,
                               ProjectRepositoryPort projectRepo,
                               ErrorDocumentRepositoryPort errorRepo,
                               ErrorRuleRepositoryPort errorRuleRepo,
                               TrackedMethodRepositoryPort trackedMethodRepo) {
        this.userRepo = userRepo;
        this.subscriptionRepo = subscriptionRepo;
        this.projectRepo = projectRepo;
        this.errorRepo = errorRepo;
        this.errorRuleRepo = errorRuleRepo;
        this.trackedMethodRepo = trackedMethodRepo;
    }

    public record Input(String userEmail, String projectId) {}

    public record Output(
            Subscription subscription,
            Long planLimit,
            Integer usagePercent,
            List<Project> projects,
            List<ErrorDocument> errors,
            List<TrackedMethodDocument> trackedMethods,
            String selectedProjectId
    ) {}

    public Output execute(Input input) {
        String userId = userRepo.findByEmail(input.userEmail()).orElseThrow().getId();

        Subscription subscription = subscriptionRepo.findByUserId(userId).orElse(null);
        Long planLimit = null;
        Integer usagePercent = null;

        if (subscription != null) {
            Plan plan = subscription.getPlan();
            planLimit = PlanLimits.forPlan(plan);
            usagePercent = plan == Plan.BUSINESS
                    ? 0
                    : (int) Math.min(100L, (subscription.getErrorCountCurrentPeriod() * 100L) / planLimit);
        }

        List<Project> projects = projectRepo.findByUserId(userId);

        // Validar ownership: ignorar projectId que não pertença ao usuário
        String activeProjectId = null;
        if (input.projectId() != null) {
            boolean owned = projects.stream().anyMatch(p -> p.getId().equals(input.projectId()));
            if (owned) activeProjectId = input.projectId();
        }
        if (activeProjectId == null && !projects.isEmpty()) {
            activeProjectId = projects.get(0).getId();
        }

        List<ErrorDocument> errors = Collections.emptyList();
        List<TrackedMethodDocument> trackedMethods = Collections.emptyList();
        String selectedProjectId = null;

        if (activeProjectId != null) {
            List<ErrorDocument> all = errorRepo.findByProjectIdOrderByLastSeenAtDesc(activeProjectId);
            List<ErrorRule> rules = errorRuleRepo.findAllByProjectId(activeProjectId);
            trackedMethods = deduplicateTrackedMethods(
                    trackedMethodRepo.findByProjectIdOrderByLastSeenAtDesc(activeProjectId)
            );
            if (rules.isEmpty()) {
                errors = all;
            } else {
                // Todas as regras suprimem sua assinatura independente do status (IGNORED ou RESOLVED)
                Set<String> filteredSigs = rules.stream()
                    .map(r -> r.getExceptionClass() + "|" + r.getRequestUri())
                    .collect(Collectors.toSet());
                errors = all.stream()
                    .filter(e -> {
                        Object rawUri = e.getRequest() != null ? e.getRequest().get("endpoint") : null;
                        String uri = rawUri instanceof String s ? s : "";
                        return !filteredSigs.contains(e.getExceptionClass() + "|" + uri);
                    })
                    .toList();
            }
            selectedProjectId = activeProjectId;
        }

        return new Output(subscription, planLimit, usagePercent, projects, errors, trackedMethods, selectedProjectId);
    }

    private List<TrackedMethodDocument> deduplicateTrackedMethods(List<TrackedMethodDocument> trackedMethods) {
        Map<String, TrackedMethodDocument> unique = new LinkedHashMap<>();
        for (TrackedMethodDocument trackedMethod : trackedMethods) {
            unique.putIfAbsent(trackedMethodKey(trackedMethod), trackedMethod);
        }
        return List.copyOf(unique.values());
    }

    private String trackedMethodKey(TrackedMethodDocument trackedMethod) {
        return String.join("|",
                safe(trackedMethod.getClassName()),
                safe(trackedMethod.getMethodName()));
    }

    private String safe(String value) {
        return value == null ? "" : value;
    }
}
