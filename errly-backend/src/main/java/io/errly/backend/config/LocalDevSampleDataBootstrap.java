package io.errly.backend.config;

import io.errly.backend.domain.ErrorAnalysisStatus;
import io.errly.backend.domain.ErrorDocument;
import io.errly.backend.domain.Project;
import io.errly.backend.domain.User;
import io.errly.backend.domain.port.ErrorDocumentRepositoryPort;
import io.errly.backend.domain.port.ProjectRepositoryPort;
import io.errly.backend.domain.port.UserRepositoryPort;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
@Profile("dev")
@Order(1)
public class LocalDevSampleDataBootstrap implements ApplicationRunner {

    private final LocalDevAuthProperties properties;
    private final LocalDevAccountCatalog accountCatalog;
    private final UserRepositoryPort userRepository;
    private final ProjectRepositoryPort projectRepository;
    private final ErrorDocumentRepositoryPort errorRepository;

    public LocalDevSampleDataBootstrap(LocalDevAuthProperties properties,
                                       LocalDevAccountCatalog accountCatalog,
                                       UserRepositoryPort userRepository,
                                       ProjectRepositoryPort projectRepository,
                                       ErrorDocumentRepositoryPort errorRepository) {
        this.properties = properties;
        this.accountCatalog = accountCatalog;
        this.userRepository = userRepository;
        this.projectRepository = projectRepository;
        this.errorRepository = errorRepository;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!properties.enabled()) {
            return;
        }

        for (LocalDevAccount account : accountCatalog.accounts()) {
            User user = userRepository.findByEmail(account.email()).orElse(null);
            if (user == null) {
                continue;
            }

            String accountKey = account.email().replace('@', '-').replace('.', '-');
            Map<String, Project> projectsByName = ensureProjects(user);
            seedErrors(accountKey, projectsByName);
        }
    }

    private Map<String, Project> ensureProjects(User user) {
        List<Project> existingProjects = projectRepository.findByUserId(user.getId());
        Map<String, Project> byName = new LinkedHashMap<>();
        for (Project project : existingProjects) {
            byName.put(project.getName(), project);
        }

        ensureProject(byName, user, "java-invoice");
        ensureProject(byName, user, "checkout-api");
        ensureProject(byName, user, "worker-sync");
        ensureProject(byName, user, "discord-bot");
        return byName;
    }

    private void ensureProject(Map<String, Project> byName, User user, String projectName) {
        if (byName.containsKey(projectName)) {
            return;
        }
        Project project = new Project();
        project.setName(projectName);
        project.setUser(user);
        byName.put(projectName, projectRepository.save(project));
    }

    private void seedErrors(String accountKey, Map<String, Project> projectsByName) {
        seedError(accountKey + "-seed-error-001", projectsByName.get("java-invoice"), "java.lang.NullPointerException",
                "Cannot invoke InvoiceMapper.toDto() because invoice is null",
                "com.errly.invoice.InvoiceService", "render", 87, 18, 4,
                ErrorAnalysisStatus.COMPLETED, "Backend Bug",
                "The invoice rendering path dereferences a null invoice before validating the repository result.",
                "Inspect InvoiceService.render and validate the repository lookup before calling InvoiceMapper.toDto.",
                "/api/invoices/884/download", "GET");
        seedError(accountKey + "-seed-error-002", projectsByName.get("java-invoice"), "org.postgresql.util.PSQLException",
                "ERROR: deadlock detected",
                "com.errly.invoice.PaymentSettlementJob", "run", 58, 9, 14,
                ErrorAnalysisStatus.COMPLETED, "Database",
                "Concurrent settlement updates are locking rows in conflicting order.",
                "Review transactional ordering in PaymentSettlementJob and enforce deterministic row update sequence.",
                "/jobs/payment-settlement", "POST");
        seedError(accountKey + "-seed-error-003", projectsByName.get("java-invoice"), "org.springframework.web.client.HttpServerErrorException$BadGateway",
                "502 Bad Gateway from tax provider",
                "com.errly.invoice.TaxProviderClient", "issue", 112, 11, 8,
                ErrorAnalysisStatus.FAILED, null, null, null,
                "/api/invoices/issue", "POST");
        seedError(accountKey + "-seed-error-004", projectsByName.get("checkout-api"), "java.lang.IllegalStateException",
                "Stripe customer id missing for paid subscription",
                "com.errly.checkout.BillingService", "createPortal", 64, 7, 18,
                ErrorAnalysisStatus.COMPLETED, "Billing",
                "The paid subscription path reaches Stripe portal creation without a persisted customer id.",
                "Inspect subscription upgrade flow and ensure Stripe customer id is stored before allowing portal access.",
                "/billing/portal", "POST");
        seedError(accountKey + "-seed-error-005", projectsByName.get("checkout-api"), "java.net.SocketTimeoutException",
                "Read timed out",
                "com.errly.checkout.InventoryGateway", "reserve", 91, 14, 6,
                ErrorAnalysisStatus.COMPLETED, "External Dependency",
                "Inventory reservation waits too long on an external service and exhausts the read timeout.",
                "Check latency and timeout settings for InventoryGateway.reserve and consider retries or circuit breaking.",
                "/api/checkout", "POST");
        seedError(accountKey + "-seed-error-006", projectsByName.get("checkout-api"), "com.fasterxml.jackson.core.JsonParseException",
                "Unexpected character ('<' (code 60))",
                "com.errly.checkout.WebhookController", "handle", 52, 5, 90,
                ErrorAnalysisStatus.SKIPPED, null, null, null,
                "/webhooks/partner", "POST");
        seedError(accountKey + "-seed-error-011", projectsByName.get("checkout-api"), "java.lang.IllegalStateException",
                "Checkout saga confirmed payment without creating the order",
                "com.errly.checkout.CheckoutSagaCoordinator", "confirmOrder", 143, 16, 2,
                ErrorAnalysisStatus.COMPLETED, "State Management",
                "The checkout flow appears to be acknowledging a successful payment callback before the order aggregate is durably persisted, which leaves the system in a split state where billing reports success but the customer never receives an order confirmation. The stack location suggests the coordinator is making a state transition based on partial downstream success instead of verifying that the full checkout transaction reached its terminal state. This kind of inconsistency usually happens when asynchronous compensation, idempotency handling, or retry logic is wired around external payment events but the local order write is not protected by the same completion contract. The immediate business impact is high because the user can be charged, inventory can be reserved, and support receives an incident that is difficult to reconcile from the dashboard alone.",
                "Trace the full path from payment confirmation through order persistence, reservation finalization, and notification dispatch to identify where the saga marks checkout as complete too early. Inspect whether `confirmOrder` can run after a retry, duplicate webhook, or timeout window in which the payment provider responds successfully but the order repository transaction has not committed or has already failed. Verify idempotency keys, message ordering, and compensation handlers for the checkout saga so you can determine whether the fix belongs in the state machine transition, in the persistence boundary, or in the webhook replay protection layer. It is also worth checking whether observability gaps are hiding an earlier exception that is swallowed before the final state is written, because that would explain why the dashboard sees a terminal payment event paired with a missing order record.",
                "/api/checkout/confirm", "POST");
        seedError(accountKey + "-seed-error-007", projectsByName.get("worker-sync"), "java.lang.IllegalArgumentException",
                "Kafka offset 4412 is behind committed offset 4418",
                "com.errly.sync.OffsetCoordinator", "commit", 33, 6, 40,
                ErrorAnalysisStatus.COMPLETED, "Concurrency",
                "A stale worker is attempting to commit an older Kafka offset after another worker already advanced the stream.",
                "Trace worker ownership and rebalance handling around OffsetCoordinator.commit to prevent stale offset commits.",
                "/workers/sync/commit", "POST");
        seedError(accountKey + "-seed-error-008", projectsByName.get("worker-sync"), "com.mongodb.MongoSocketReadTimeoutException",
                "Timeout while receiving message",
                "com.errly.sync.SyncProjectionRepository", "persist", 74, 4, 55,
                ErrorAnalysisStatus.FAILED, null, null, null,
                "/workers/sync/projection", "POST");
        seedError(accountKey + "-seed-error-009", projectsByName.get("discord-bot"), "discord4j.rest.http.client.ClientException",
                "Missing Access",
                "com.errly.discord.DiscordAlertPublisher", "send", 49, 12, 13,
                ErrorAnalysisStatus.COMPLETED, "Permissions",
                "The bot is trying to publish into a channel where it no longer has permission.",
                "Verify bot role permissions and channel access before publishing Discord alerts.",
                "/alerts/discord/send", "POST");
        seedError(accountKey + "-seed-error-010", projectsByName.get("discord-bot"), "java.lang.RuntimeException",
                "AI summary payload exceeded Discord message limit",
                "com.errly.discord.DiscordMessageFormatter", "format", 28, 3, 200,
                ErrorAnalysisStatus.COMPLETED, "Formatting",
                "The generated alert message is larger than the channel message limit and needs truncation or splitting.",
                "Review DiscordMessageFormatter.format and cap AI summary size before sending messages.",
                "/alerts/discord/preview", "POST");
    }

    private void seedError(String errorId,
                           Project project,
                           String exceptionClass,
                           String message,
                           String topClass,
                           String topMethod,
                           int topLine,
                           long totalHits,
                           long lastSeenMinutesAgo,
                           ErrorAnalysisStatus analysisStatus,
                           String analysisCategory,
                           String analysisExplanation,
                           String analysisInvestigationPrompt,
                           String endpoint,
                           String httpMethod) {
        if (project == null || errorRepository.findById(errorId).isPresent()) {
            return;
        }

        Instant now = Instant.now();
        ErrorDocument error = new ErrorDocument();
        error.setId(errorId);
        error.setProjectId(project.getId());
        error.setExceptionClass(exceptionClass);
        error.setMessage(message);
        error.setStacktrace(exceptionClass + "\n\tat " + topClass + "." + topMethod + "(" + simpleClassName(topClass) + ".java:" + topLine + ")");
        error.setTopClass(topClass);
        error.setTopMethod(topMethod);
        error.setTopLine(topLine);
        error.setAnalysisStatus(analysisStatus);
        error.setAnalysisCategory(analysisCategory);
        error.setAnalysisExplanation(analysisExplanation);
        error.setAnalysisInvestigationPrompt(analysisInvestigationPrompt);
        error.setAnalysisModel(analysisStatus == ErrorAnalysisStatus.COMPLETED ? "gpt-5.4-mini" : null);
        error.setAnalysisGeneratedAt(analysisStatus == ErrorAnalysisStatus.COMPLETED ? now.minus(lastSeenMinutesAgo + 3, ChronoUnit.MINUTES) : null);
        error.setCount(totalHits);
        error.setFirstSeenAt(now.minus(lastSeenMinutesAgo + 180, ChronoUnit.MINUTES));
        error.setLastSeenAt(now.minus(lastSeenMinutesAgo, ChronoUnit.MINUTES));
        error.setRecentHits(Math.min(totalHits / 2, 7));
        error.setRecentWindowStart(now.minus(lastSeenMinutesAgo + 10, ChronoUnit.MINUTES));
        error.setRequest(Map.of("endpoint", endpoint, "httpMethod", httpMethod));
        error.setJvm(Map.of("service", project.getName(), "env", "dev"));
        error.setExpiresAt(now.plus(21, ChronoUnit.DAYS));
        errorRepository.save(error);
    }

    private String simpleClassName(String topClass) {
        int lastDot = topClass.lastIndexOf('.');
        return lastDot >= 0 ? topClass.substring(lastDot + 1) : topClass;
    }
}
