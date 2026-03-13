package io.errortracker;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.web.servlet.FilterRegistrationBean;

import static org.assertj.core.api.Assertions.assertThat;

class ErrorTrackerContentCachingFilterTest {

    ApplicationContextRunner runner = new ApplicationContextRunner()
        .withConfiguration(AutoConfigurations.of(ErrorTrackerAutoConfiguration.class))
        .withPropertyValues(
            "error-tracker.endpoint=http://localhost:8080",
            "error-tracker.api-key=test-key"
        );

    @Test
    void filterBeanNotRegisteredByDefault() {
        runner.run(ctx ->
            assertThat(ctx).doesNotHaveBean(FilterRegistrationBean.class)
        );
    }

    @Test
    void filterBeanRegisteredWhenPropertyEnabled() {
        runner.withPropertyValues("error-tracker.capture-inbound-http-body=true")
            .run(ctx ->
                assertThat(ctx).hasSingleBean(FilterRegistrationBean.class)
            );
    }
}
