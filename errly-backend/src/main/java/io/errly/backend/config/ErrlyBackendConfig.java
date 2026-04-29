package io.errly.backend.config;

import io.errly.backend.infrastructure.llm.LlmProperties;
import io.errly.backend.infrastructure.llm.ErrorAnalysisPromptFactory;
import io.errly.backend.infrastructure.llm.ErrorAnalysisValidator;
import io.errly.backend.infrastructure.llm.OpenAiResponsesClient;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Primary;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
@EnableConfigurationProperties(LlmProperties.class)
public class ErrlyBackendConfig implements WebMvcConfigurer {

    @Autowired
    private LoginRateLimitInterceptor loginRateLimitInterceptor;

    @Primary
    @Bean
    public TaskExecutor errlyTaskExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(5);
        executor.setThreadNamePrefix("error-tracker-llm-");
        executor.initialize();
        return executor;
    }

    @Bean
    public RestTemplate restTemplate() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5000);
        factory.setReadTimeout(10000);
        return new RestTemplate(factory);
    }

    @Bean("openAiRestTemplate")
    public RestTemplate openAiRestTemplate(LlmProperties properties) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(properties.timeoutMillis());
        factory.setReadTimeout(properties.timeoutMillis());
        return new RestTemplate(factory);
    }

    @Bean
    public ErrorAnalysisPromptFactory errorAnalysisPromptFactory(LlmProperties properties) {
        return new ErrorAnalysisPromptFactory(properties);
    }

    @Bean
    public ErrorAnalysisValidator errorAnalysisValidator(ObjectMapper objectMapper) {
        return new ErrorAnalysisValidator(objectMapper);
    }

    @Bean
    public OpenAiResponsesClient openAiResponsesClient(
            @Qualifier("openAiRestTemplate") RestTemplate restTemplate,
            LlmProperties properties,
            ObjectMapper objectMapper
    ) {
        return new OpenAiResponsesClient(restTemplate, properties, objectMapper);
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(loginRateLimitInterceptor).addPathPatterns("/auth/login");
    }
}
