package io.errly.backend.application.usecase.metrics;

import io.errly.backend.domain.Plan;
import io.errly.backend.domain.Project;
import io.errly.backend.domain.Subscription;
import io.errly.backend.domain.ErrorDocument;
import io.errly.backend.domain.ErrorRule;
import io.errly.backend.domain.ErrorRuleStatus;
import io.errly.backend.domain.port.ErrorDocumentRepositoryPort;
import io.errly.backend.domain.port.ErrorRuleRepositoryPort;
import io.errly.backend.domain.port.ProjectRepositoryPort;
import io.errly.backend.domain.port.SubscriptionRepositoryPort;
import io.errly.backend.domain.port.UserRepositoryPort;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Component
public class GetMetricsUseCase {

    private static final DateTimeFormatter DAY_FORMAT = DateTimeFormatter.ISO_LOCAL_DATE;
    private static final DateTimeFormatter TIMESTAMP_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm 'UTC'");

    private final UserRepositoryPort userRepo;
    private final SubscriptionRepositoryPort subscriptionRepo;
    private final ProjectRepositoryPort projectRepo;
    private final ErrorDocumentRepositoryPort errorRepo;
    private final ErrorRuleRepositoryPort errorRuleRepo;
    private final Clock clock;

    public record Input(String userEmail, String projectId) {}

    public record Summary(
            long totalErrors7d,
            long totalErrors30d,
            long resolvedErrors7d,
            long resolvedErrors30d,
            long returnedErrors7d,
            long returnedErrors30d
    ) {}

    public record TrendPoint(
            String date,
            long activeOccurrences,
            long resolvedOccurrences,
            Map<String, Long> activeCategoryOccurrences,
            Map<String, Long> resolvedCategoryOccurrences
    ) {}

    public record TopErrorGroup(
            String errorId,
            String title,
            long occurrenceCount,
            String lastSeenLabel,
            String category,
            boolean isNew,
            boolean isReturned
    ) {}

    public record ProjectHealthRow(
            String projectId,
            String projectName,
            long totalOccurrences,
            String topErrorTitle,
            long topErrorCount,
            String topErrorLastSeenLabel
    ) {}

    public record Output(
            Plan plan,
            boolean allProjectsEnabled,
            boolean categoryFilterEnabled,
            List<Project> projects,
            String selectedProjectId,
            String selectedProjectName,
            Summary summary,
            Map<String, Summary> summariesByCategory,
            List<String> availableCategories,
            List<TrendPoint> trend,
            List<TopErrorGroup> topErrorGroups,
            List<ProjectHealthRow> projectsWithErrors
    ) {}

    private record ResolvedEntry(
            String signature,
            String category,
            Instant resolvedAt
    ) {}

    @Autowired
    public GetMetricsUseCase(UserRepositoryPort userRepo,
                             SubscriptionRepositoryPort subscriptionRepo,
                             ProjectRepositoryPort projectRepo,
                             ErrorDocumentRepositoryPort errorRepo,
                             ErrorRuleRepositoryPort errorRuleRepo) {
        this(userRepo, subscriptionRepo, projectRepo, errorRepo, errorRuleRepo, Clock.systemUTC());
    }

    GetMetricsUseCase(UserRepositoryPort userRepo,
                      SubscriptionRepositoryPort subscriptionRepo,
                      ProjectRepositoryPort projectRepo,
                      ErrorDocumentRepositoryPort errorRepo,
                      ErrorRuleRepositoryPort errorRuleRepo,
                      Clock clock) {
        this.userRepo = userRepo;
        this.subscriptionRepo = subscriptionRepo;
        this.projectRepo = projectRepo;
        this.errorRepo = errorRepo;
        this.errorRuleRepo = errorRuleRepo;
        this.clock = clock;
    }

    public Output execute(Input input) {
        String userId = userRepo.findByEmail(input.userEmail()).orElseThrow().getId();
        Subscription subscription = subscriptionRepo.findByUserId(userId).orElse(null);
        Plan plan = subscription != null ? subscription.getPlan() : Plan.FREE;
        List<Project> projects = projectRepo.findByUserId(userId);
        String selectedProjectId = resolveSelectedProjectId(plan, input.projectId(), projects);
        List<Project> scopedProjects = "all".equals(selectedProjectId)
                ? projects
                : projects.stream().filter(project -> project.getId().equals(selectedProjectId)).toList();

        Map<String, List<ErrorDocument>> errorsByProjectId = new LinkedHashMap<>();
        Map<String, ErrorDocument> errorsBySignature = new LinkedHashMap<>();
        Map<String, ErrorRule> rulesBySignature = new LinkedHashMap<>();
        List<ErrorDocument> scopedErrors = new ArrayList<>();
        for (Project project : scopedProjects) {
            List<ErrorDocument> projectErrors = errorRepo.findByProjectIdOrderByLastSeenAtDesc(project.getId());
            errorsByProjectId.put(project.getId(), projectErrors);
            scopedErrors.addAll(projectErrors);
            for (ErrorDocument error : projectErrors) {
                errorsBySignature.put(errorSignature(error), error);
            }
            for (ErrorRule rule : errorRuleRepo.findAllByProjectId(project.getId())) {
                rulesBySignature.put(ruleSignature(rule), rule);
            }
        }

        List<ErrorDocument> activeErrors = scopedErrors.stream()
                .filter(error -> {
                    ErrorRule rule = rulesBySignature.get(errorSignature(error));
                    return rule == null;
                })
                .toList();
        List<ResolvedEntry> resolvedEntries = rulesBySignature.values().stream()
                .filter(rule -> rule.getStatus() == ErrorRuleStatus.RESOLVED)
                .map(rule -> toResolvedEntry(rule, errorsBySignature))
                .filter(Objects::nonNull)
                .toList();
        String selectedProjectName = resolveSelectedProjectName(selectedProjectId, projects);

        return new Output(
                plan,
                plan != Plan.FREE,
                plan != Plan.FREE,
                projects,
                selectedProjectId,
                selectedProjectName,
                buildSummary(activeErrors, resolvedEntries),
                buildSummariesByCategory(activeErrors, resolvedEntries, plan),
                buildAvailableCategories(activeErrors, resolvedEntries, plan),
                buildTrend(activeErrors, resolvedEntries),
                buildTopGroups(activeErrors),
                plan != Plan.FREE && "all".equals(selectedProjectId)
                        ? buildProjectRows(projects, activeErrors)
                        : List.of()
        );
    }

    private String resolveSelectedProjectId(Plan plan, String requestedProjectId, List<Project> projects) {
        if (plan == Plan.FREE) {
            return projects.isEmpty() ? null : projects.get(0).getId();
        }
        if (requestedProjectId == null || requestedProjectId.isBlank() || "all".equals(requestedProjectId)) {
            return "all";
        }
        return projects.stream().anyMatch(project -> project.getId().equals(requestedProjectId)) ? requestedProjectId : "all";
    }

    private String resolveSelectedProjectName(String selectedProjectId, List<Project> projects) {
        if (selectedProjectId == null || "all".equals(selectedProjectId)) {
            return "All projects";
        }
        return projects.stream()
                .filter(project -> project.getId().equals(selectedProjectId))
                .map(Project::getName)
                .findFirst()
                .orElse("Selected project");
    }

    private Summary buildSummary(List<ErrorDocument> activeErrors, List<ResolvedEntry> resolvedEntries) {
        Instant now = Instant.now(clock);
        Instant start7d = now.minus(7, ChronoUnit.DAYS);
        Instant start30d = now.minus(30, ChronoUnit.DAYS);

        long totalErrors7d = approximateCountInWindow(activeErrors, start7d, now);
        long totalErrors30d = approximateCountInWindow(activeErrors, start30d, now);
        long resolvedErrors7d = countResolvedEntriesInWindow(resolvedEntries, start7d, now);
        long resolvedErrors30d = countResolvedEntriesInWindow(resolvedEntries, start30d, now);
        long returnedErrors7d = countReturnedErrors(activeErrors, start7d, now);
        long returnedErrors30d = countReturnedErrors(activeErrors, start30d, now);

        return new Summary(
                totalErrors7d,
                totalErrors30d,
                resolvedErrors7d,
                resolvedErrors30d,
                returnedErrors7d,
                returnedErrors30d
        );
    }

    private Map<String, Summary> buildSummariesByCategory(List<ErrorDocument> activeErrors,
                                                          List<ResolvedEntry> resolvedEntries,
                                                          Plan plan) {
        if (plan == Plan.FREE) {
            return Map.of();
        }

        Map<String, List<ErrorDocument>> activeErrorsByCategory = new LinkedHashMap<>();
        for (ErrorDocument error : activeErrors) {
            String category = normalizedCategory(error.getAnalysisCategory());
            if (category == null) {
                continue;
            }
            activeErrorsByCategory.computeIfAbsent(category, ignored -> new ArrayList<>()).add(error);
        }
        Map<String, List<ResolvedEntry>> resolvedEntriesByCategory = new LinkedHashMap<>();
        for (ResolvedEntry resolvedEntry : resolvedEntries) {
            if (resolvedEntry.category() == null) {
                continue;
            }
            resolvedEntriesByCategory.computeIfAbsent(resolvedEntry.category(), ignored -> new ArrayList<>()).add(resolvedEntry);
        }

        Map<String, Summary> summaries = new LinkedHashMap<>();
        for (String category : activeErrorsByCategory.keySet()) {
            summaries.put(category, buildSummary(
                    activeErrorsByCategory.getOrDefault(category, List.of()),
                    resolvedEntriesByCategory.getOrDefault(category, List.of())
            ));
        }
        for (String category : resolvedEntriesByCategory.keySet()) {
            summaries.putIfAbsent(category, buildSummary(
                    activeErrorsByCategory.getOrDefault(category, List.of()),
                    resolvedEntriesByCategory.getOrDefault(category, List.of())
            ));
        }
        return Map.copyOf(summaries);
    }

    private List<TrendPoint> buildTrend(List<ErrorDocument> activeErrors, List<ResolvedEntry> resolvedEntries) {
        LocalDate today = LocalDate.now(clock);
        LocalDate start = today.minusDays(29);
        Map<LocalDate, Long> activePoints = new LinkedHashMap<>();
        Map<LocalDate, Long> resolvedPoints = new LinkedHashMap<>();
        Map<LocalDate, Map<String, Long>> activeCategoryPoints = new LinkedHashMap<>();
        Map<LocalDate, Map<String, Long>> resolvedCategoryPoints = new LinkedHashMap<>();
        for (int i = 0; i < 30; i++) {
            LocalDate date = start.plusDays(i);
            activePoints.put(date, 0L);
            resolvedPoints.put(date, 0L);
            activeCategoryPoints.put(date, new LinkedHashMap<>());
            resolvedCategoryPoints.put(date, new LinkedHashMap<>());
        }

        for (ErrorDocument error : activeErrors) {
            LocalDate first = toUtcDate(error.getFirstSeenAt());
            LocalDate last = toUtcDate(error.getLastSeenAt());
            if (first == null || last == null) {
                continue;
            }

            LocalDate effectiveStart = first.isAfter(start) ? first : start;
            LocalDate effectiveEnd = last.isBefore(today) ? last : today;
            if (effectiveEnd.isBefore(effectiveStart)) {
                continue;
            }

            long days = ChronoUnit.DAYS.between(effectiveStart, effectiveEnd) + 1;
            long base = days > 0 ? error.getCount() / days : error.getCount();
            long remainder = days > 0 ? error.getCount() % days : 0;
            if (base == 0 && error.getCount() > 0) {
                base = 1;
                remainder = 0;
            }

            LocalDate cursor = effectiveStart;
            long remainingRemainder = remainder;
            while (!cursor.isAfter(effectiveEnd)) {
                long increment = base;
                if (remainingRemainder > 0) {
                    increment += 1;
                    remainingRemainder--;
                }
                if (activePoints.containsKey(cursor)) {
                    activePoints.put(cursor, activePoints.get(cursor) + increment);
                    String category = normalizedCategory(error.getAnalysisCategory());
                    if (category != null) {
                        Map<String, Long> dayCategories = activeCategoryPoints.get(cursor);
                        dayCategories.put(category, dayCategories.getOrDefault(category, 0L) + increment);
                    }
                }
                cursor = cursor.plusDays(1);
            }
        }

        for (ResolvedEntry resolvedEntry : resolvedEntries) {
            LocalDate resolvedDate = toUtcDate(resolvedEntry.resolvedAt());
            if (resolvedDate == null || !resolvedPoints.containsKey(resolvedDate)) {
                continue;
            }
            resolvedPoints.put(resolvedDate, resolvedPoints.get(resolvedDate) + 1);
            if (resolvedEntry.category() != null) {
                Map<String, Long> dayCategories = resolvedCategoryPoints.get(resolvedDate);
                dayCategories.put(resolvedEntry.category(), dayCategories.getOrDefault(resolvedEntry.category(), 0L) + 1);
            }
        }

        return activePoints.entrySet().stream()
                .map(entry -> new TrendPoint(
                        entry.getKey().format(DAY_FORMAT),
                        entry.getValue(),
                        resolvedPoints.getOrDefault(entry.getKey(), 0L),
                        Map.copyOf(activeCategoryPoints.getOrDefault(entry.getKey(), Map.of())),
                        Map.copyOf(resolvedCategoryPoints.getOrDefault(entry.getKey(), Map.of()))
                ))
                .toList();
    }

    private List<String> buildAvailableCategories(List<ErrorDocument> errors,
                                                  List<ResolvedEntry> resolvedEntries,
                                                  Plan plan) {
        if (plan == Plan.FREE) {
            return List.of();
        }
        List<String> categories = new ArrayList<>();
        errors.stream()
                .map(ErrorDocument::getAnalysisCategory)
                .map(this::normalizedCategory)
                .filter(category -> category != null && !category.isBlank())
                .forEach(categories::add);
        resolvedEntries.stream()
                .map(ResolvedEntry::category)
                .filter(category -> category != null && !category.isBlank())
                .forEach(categories::add);
        return categories.stream().distinct().sorted().toList();
    }

    private List<TopErrorGroup> buildTopGroups(List<ErrorDocument> errors) {
        Instant now = Instant.now(clock);
        Instant start7d = now.minus(7, ChronoUnit.DAYS);

        return errors.stream()
                .sorted(Comparator
                        .comparingLong(ErrorDocument::getCount).reversed()
                        .thenComparing(ErrorDocument::getLastSeenAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .limit(5)
                .map(error -> new TopErrorGroup(
                        error.getId(),
                        titleFor(error),
                        error.getCount(),
                        formatTimestamp(error.getLastSeenAt()),
                        error.getAnalysisCategory(),
                        isNewError(error, start7d, now),
                        isReturnedError(error, start7d, now)
                ))
                .toList();
    }

    private List<ProjectHealthRow> buildProjectRows(List<Project> projects, List<ErrorDocument> activeErrors) {
        Map<String, List<ErrorDocument>> errorsByProjectId = new LinkedHashMap<>();
        for (ErrorDocument error : activeErrors) {
            errorsByProjectId.computeIfAbsent(error.getProjectId(), ignored -> new ArrayList<>()).add(error);
        }
        return projects.stream()
                .map(project -> buildProjectRow(project, errorsByProjectId.getOrDefault(project.getId(), List.of())))
                .filter(row -> row != null && row.totalOccurrences() > 0)
                .sorted(Comparator.comparingLong(ProjectHealthRow::totalOccurrences).reversed())
                .toList();
    }

    private ProjectHealthRow buildProjectRow(Project project, List<ErrorDocument> errors) {
        if (errors.isEmpty()) {
            return null;
        }

        ErrorDocument topError = errors.stream()
                .max(Comparator
                        .comparingLong(ErrorDocument::getCount)
                        .thenComparing(ErrorDocument::getLastSeenAt, Comparator.nullsLast(Comparator.naturalOrder())))
                .orElse(null);
        if (topError == null) {
            return null;
        }

        long totalOccurrences = errors.stream().mapToLong(ErrorDocument::getCount).sum();
        return new ProjectHealthRow(
                project.getId(),
                project.getName(),
                totalOccurrences,
                titleFor(topError),
                topError.getCount(),
                formatTimestamp(topError.getLastSeenAt())
        );
    }

    private long approximateCountInWindow(List<ErrorDocument> errors, Instant startInclusive, Instant endExclusive) {
        return errors.stream()
                .mapToLong(error -> estimateWindowContribution(error, startInclusive, endExclusive))
                .sum();
    }

    private long estimateWindowContribution(ErrorDocument error, Instant startInclusive, Instant endExclusive) {
        if (error.getFirstSeenAt() == null || error.getLastSeenAt() == null || error.getCount() <= 0) {
            return 0L;
        }
        Instant effectiveStart = error.getFirstSeenAt().isAfter(startInclusive) ? error.getFirstSeenAt() : startInclusive;
        Instant effectiveEnd = error.getLastSeenAt().isBefore(endExclusive) ? error.getLastSeenAt() : endExclusive;
        if (!effectiveEnd.isAfter(effectiveStart)) {
            return 0L;
        }

        long totalWindowSeconds = Math.max(1L, ChronoUnit.SECONDS.between(error.getFirstSeenAt(), error.getLastSeenAt()) + 1);
        long overlapSeconds = Math.max(0L, ChronoUnit.SECONDS.between(effectiveStart, effectiveEnd));
        double ratio = (double) overlapSeconds / (double) totalWindowSeconds;
        long estimate = Math.round(error.getCount() * ratio);
        return estimate > 0 ? estimate : 1L;
    }

    private long countReturnedErrors(List<ErrorDocument> errors, Instant startInclusive, Instant endExclusive) {
        return errors.stream()
                .filter(error -> isReturnedError(error, startInclusive, endExclusive))
                .count();
    }

    private long countResolvedEntriesInWindow(List<ResolvedEntry> resolvedEntries,
                                             Instant startInclusive,
                                             Instant endExclusive) {
        return resolvedEntries.stream()
                .filter(entry -> isBetween(entry.resolvedAt(), startInclusive, endExclusive))
                .count();
    }

    private boolean isNewError(ErrorDocument error, Instant startInclusive, Instant endExclusive) {
        return isBetween(error.getFirstSeenAt(), startInclusive, endExclusive);
    }

    private boolean isReturnedError(ErrorDocument error, Instant startInclusive, Instant endExclusive) {
        return error.getFirstSeenAt() != null
                && error.getLastSeenAt() != null
                && error.getFirstSeenAt().isBefore(startInclusive)
                && isBetween(error.getLastSeenAt(), startInclusive, endExclusive);
    }

    private boolean isBetween(Instant timestamp, Instant startInclusive, Instant endExclusive) {
        return timestamp != null && !timestamp.isBefore(startInclusive) && timestamp.isBefore(endExclusive);
    }

    private String titleFor(ErrorDocument error) {
        if (error.getMessage() != null && !error.getMessage().isBlank()) {
            return error.getMessage();
        }
        if (error.getExceptionClass() != null && !error.getExceptionClass().isBlank()) {
            return error.getExceptionClass();
        }
        return "Unknown error";
    }

    private String formatTimestamp(Instant timestamp) {
        if (timestamp == null) {
            return "Never";
        }
        return TIMESTAMP_FORMAT.withZone(ZoneOffset.UTC).format(timestamp);
    }

    private LocalDate toUtcDate(Instant timestamp) {
        return timestamp == null ? null : timestamp.atZone(ZoneOffset.UTC).toLocalDate();
    }

    private String normalizedCategory(String category) {
        return category == null || category.isBlank() ? null : category.trim();
    }

    private ResolvedEntry toResolvedEntry(ErrorRule rule, Map<String, ErrorDocument> errorsBySignature) {
        ErrorDocument error = errorsBySignature.get(ruleSignature(rule));
        if (error == null) {
            return null;
        }
        return new ResolvedEntry(
                ruleSignature(rule),
                normalizedCategory(error.getAnalysisCategory()),
                rule.getCreatedAt()
        );
    }

    private String errorSignature(ErrorDocument error) {
        Object rawUri = error.getRequest() != null ? error.getRequest().get("endpoint") : null;
        String uri = rawUri instanceof String s ? s : "";
        return safe(error.getExceptionClass()) + "|" + uri;
    }

    private String ruleSignature(ErrorRule rule) {
        return safe(rule.getExceptionClass()) + "|" + safe(rule.getRequestUri());
    }

    private String safe(String value) {
        return value == null ? "" : value;
    }
}
