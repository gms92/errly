package io.errly.backend.web;

import io.errly.backend.domain.ErrorDocument;
import io.errly.backend.domain.Project;
import io.errly.backend.domain.User;
import io.errly.backend.repository.ErrorDocumentRepository;
import io.errly.backend.repository.SubscriptionRepository;
import io.errly.backend.repository.UserRepository;
import io.errly.backend.service.ProjectService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.lang.reflect.Field;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(DashboardController.class)
class DashboardControllerTest {

    @Autowired
    MockMvc mockMvc;

    @MockBean
    ProjectService projectService;

    @MockBean
    ErrorDocumentRepository errorRepo;

    @MockBean
    UserRepository userRepo;

    @MockBean
    SubscriptionRepository subscriptionRepo;

    private static void setId(Object obj, String id) throws Exception {
        Field f = obj.getClass().getDeclaredField("id");
        f.setAccessible(true);
        f.set(obj, id);
    }

    @Test
    @WithMockUser(username = "user@example.com")
    void dashboardRendersOutboundHttpUrlAndMethod() throws Exception {
        User user = new User();
        user.setEmail("user@example.com");
        setId(user, "user-1");

        Project project = new Project();
        project.setName("My App");
        setId(project, "proj-1");

        ErrorDocument error = new ErrorDocument();
        error.setExceptionClass("org.springframework.web.client.HttpClientErrorException$NotFound");
        error.setMessage("404 NOT FOUND: [no body]");
        error.setTopClass("org.springframework.web.client.HttpClientErrorException");
        error.setTopMethod("create");
        error.setTopLine(112);
        error.setCount(9);
        error.setFirstSeenAt(Instant.now());
        error.setLastSeenAt(Instant.now());
        error.setRequest(Map.of(
            "httpMethod", "GET",
            "endpoint", "/simulate/http-not-found",
            "statusCode", 500,
            "outboundMethod", "GET",
            "outboundUrl", "https://external-api.example.com/users/42",
            "outboundStatusCode", 404
        ));

        when(userRepo.findByEmail("user@example.com")).thenReturn(Optional.of(user));
        when(projectService.getProjectsForUser(any())).thenReturn(List.of(project));
        when(errorRepo.findByProjectIdOrderByLastSeenAtDesc("proj-1")).thenReturn(List.of(error));

        mockMvc.perform(get("/dashboard"))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("/simulate/http-not-found")))
            .andExpect(content().string(containsString("https://external-api.example.com/users/42")));
    }

    @Test
    @WithMockUser(username = "user@example.com")
    void errorDetailRendersOutboundHttpUrlAndMethod() throws Exception {
        ErrorDocument error = new ErrorDocument();
        error.setExceptionClass("org.springframework.web.client.HttpClientErrorException$NotFound");
        error.setMessage("404 NOT FOUND: [no body]");
        error.setTopClass("org.springframework.web.client.HttpClientErrorException");
        error.setTopMethod("create");
        error.setTopLine(112);
        error.setCount(9);
        error.setFirstSeenAt(Instant.now());
        error.setLastSeenAt(Instant.now());
        error.setRequest(Map.of(
            "httpMethod", "GET",
            "endpoint", "/simulate/http-not-found",
            "statusCode", 500,
            "outboundMethod", "GET",
            "outboundUrl", "https://external-api.example.com/users/42",
            "outboundStatusCode", 404
        ));

        when(errorRepo.findById("err-1")).thenReturn(Optional.of(error));

        mockMvc.perform(get("/errors/err-1"))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("/simulate/http-not-found")))
            .andExpect(content().string(containsString("https://external-api.example.com/users/42")))
            .andExpect(content().string(containsString("Outbound HTTP Call")));
    }
}
