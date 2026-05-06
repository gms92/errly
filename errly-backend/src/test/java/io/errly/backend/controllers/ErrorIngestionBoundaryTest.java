package io.errly.backend.controllers;

import io.errly.backend.application.ingestion.IngestionCommandPublisher;
import io.errly.backend.application.ingestion.IngestionUnavailableException;
import io.errly.backend.application.usecase.ingestion.IngestErrorUseCase;
import io.errly.backend.boundaries.ErrorIngestionBoundary;
import io.errly.backend.config.RateLimitingConfig;
import io.errly.backend.domain.ApiKey;
import io.errly.backend.domain.Plan;
import io.errly.backend.domain.Project;
import io.errly.backend.domain.Subscription;
import io.errly.backend.domain.SubscriptionStatus;
import io.errly.backend.domain.User;
import io.errly.backend.domain.port.ApiKeyRepositoryPort;
import io.errly.backend.domain.port.PasswordEncoderPort;
import io.errly.backend.domain.port.SubscriptionRepositoryPort;
import io.github.bucket4j.Bucket;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentCaptor.forClass;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = ErrorIngestionBoundary.class, excludeAutoConfiguration = UserDetailsServiceAutoConfiguration.class)
@Import(ErrorIngestionBoundaryTest.TestSecurityConfig.class)
class ErrorIngestionBoundaryTest {

    @TestConfiguration
    @EnableWebSecurity
    static class TestSecurityConfig {
        @Bean
        SecurityFilterChain testFilterChain(HttpSecurity http) throws Exception {
            http.csrf(csrf -> csrf.disable())
                .authorizeHttpRequests(auth -> auth.anyRequest().permitAll());
            return http.build();
        }
    }

    @Autowired
    MockMvc mockMvc;

    @MockBean
    ApiKeyRepositoryPort apiKeyRepo;

    @MockBean
    IngestionCommandPublisher commandPublisher;

    @MockBean
    PasswordEncoderPort encoder;

    @MockBean
    SubscriptionRepositoryPort subscriptionRepo;

    @MockBean
    RateLimitingConfig rateLimitingConfig;

    private static User buildUserWithId(String id) throws Exception {
        User user = new User();
        var field = User.class.getDeclaredField("id");
        field.setAccessible(true);
        field.set(user, id);
        return user;
    }

    private static Project buildProjectWithId(String id, User user) throws Exception {
        Project project = new Project();
        var field = Project.class.getDeclaredField("id");
        field.setAccessible(true);
        field.set(project, id);
        project.setUser(user);
        return project;
    }

    private static ApiKey buildApiKey(String prefix, String hash, Project project) {
        ApiKey key = new ApiKey();
        key.setKeyPrefix(prefix);
        key.setKeyHash(hash);
        key.setProject(project);
        return key;
    }

    private static Subscription buildSubscription(String userId, Plan plan) {
        Subscription subscription = new Subscription();
        subscription.setUserId(userId);
        subscription.setPlan(plan);
        subscription.setBillingAnchorDay(1);
        subscription.setCurrentPeriodStart(java.time.LocalDate.now());
        subscription.setCurrentPeriodEnd(java.time.LocalDate.now().plusMonths(1));
        subscription.setErrorCountCurrentPeriod(0L);
        subscription.setWarningEmailSent(false);
        subscription.setLimitEmailSent(false);
        subscription.setStatus(SubscriptionStatus.ACTIVE);
        return subscription;
    }

    @Test
    void acceptsValidPayloadAndPublishesErrorCommand() throws Exception {
        User user = buildUserWithId("user-1");
        Project project = buildProjectWithId("project-1", user);
        ApiKey key = buildApiKey("abcd1234", "hash", project);
        Bucket bucket = org.mockito.Mockito.mock(Bucket.class);

        when(apiKeyRepo.findByKeyPrefix("abcd1234")).thenReturn(Optional.of(key));
        when(encoder.matches(any(), any())).thenReturn(true);
        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(buildSubscription("user-1", Plan.PRO)));
        when(rateLimitingConfig.ingestBucketFor("abcd1234")).thenReturn(bucket);
        when(bucket.tryConsume(1)).thenReturn(true);

        mockMvc.perform(post("/api/errors")
                .header("X-API-Key", "abcd1234-secret")
                .contentType(APPLICATION_JSON)
                .content("""
                    {
                      "exceptionClass": "java.lang.NullPointerException",
                      "message": "null",
                      "stacktrace": "at Foo.bar(Foo.java:10)",
                      "topClass": "Foo",
                      "topMethod": "bar",
                      "topLine": 10
                    }
                    """))
            .andExpect(status().isAccepted());

        var captor = forClass(IngestErrorUseCase.Input.class);
        verify(commandPublisher).publishError(captor.capture());
        IngestErrorUseCase.Input captured = captor.getValue();
        assertEquals("project-1", captured.projectId());
        assertEquals("user-1", captured.userId());
        assertEquals(Plan.PRO, captured.plan());
        assertNotNull(captured.payload());
        assertEquals("java.lang.NullPointerException", captured.payload().exceptionClass());
        assertEquals("Foo", captured.payload().topClass());
    }

    @Test
    void rejectsInvalidPayloadThroughValidation() throws Exception {
        mockMvc.perform(post("/api/errors")
                .header("X-API-Key", "abcd1234-secret")
                .contentType(APPLICATION_JSON)
                .content("""
                    {
                      "exceptionClass": "",
                      "message": "null",
                      "stacktrace": "",
                      "topClass": "Foo",
                      "topMethod": "bar"
                    }
                    """))
            .andExpect(status().isBadRequest());

        verifyNoInteractions(commandPublisher);
    }

    @Test
    void returns503WhenPublisherIsUnavailable() throws Exception {
        User user = buildUserWithId("user-1");
        Project project = buildProjectWithId("project-1", user);
        ApiKey key = buildApiKey("abcd1234", "hash", project);
        Bucket bucket = org.mockito.Mockito.mock(Bucket.class);

        when(apiKeyRepo.findByKeyPrefix("abcd1234")).thenReturn(Optional.of(key));
        when(encoder.matches(any(), any())).thenReturn(true);
        when(subscriptionRepo.findByUserId("user-1")).thenReturn(Optional.of(buildSubscription("user-1", Plan.PRO)));
        when(rateLimitingConfig.ingestBucketFor("abcd1234")).thenReturn(bucket);
        when(bucket.tryConsume(1)).thenReturn(true);
        doThrow(new IngestionUnavailableException("broker unavailable")).when(commandPublisher).publishError(any());

        mockMvc.perform(post("/api/errors")
                .header("X-API-Key", "abcd1234-secret")
                .contentType(APPLICATION_JSON)
                .content("""
                    {
                      "exceptionClass": "java.lang.NullPointerException",
                      "message": "null",
                      "stacktrace": "at Foo.bar(Foo.java:10)",
                      "topClass": "Foo",
                      "topMethod": "bar",
                      "topLine": 10
                    }
                    """))
            .andExpect(status().isServiceUnavailable())
            .andExpect(content().json("""
                {"error":"ingestion_unavailable"}
                """));
    }
}
