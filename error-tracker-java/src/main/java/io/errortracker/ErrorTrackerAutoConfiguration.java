package io.errortracker;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.client.RestTemplateCustomizer;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;

@AutoConfiguration
@EnableConfigurationProperties(ErrorTrackerProperties.class)
public class ErrorTrackerAutoConfiguration {

    @Bean
    public ErrorSender errorSender(ErrorTrackerProperties props) {
        return new ErrorSender(props.getEndpoint(), props.getApiKey());
    }

    @Bean
    public BodyMasker bodyMasker(ErrorTrackerProperties props) {
        return new BodyMasker(props);
    }

    @Bean
    public ErrorTrackerExceptionHandler errorTrackerExceptionHandler(ErrorSender sender, BodyMasker bodyMasker, ErrorTrackerProperties props) {
        return new ErrorTrackerExceptionHandler(sender, bodyMasker, props);
    }

    @Bean
    @ConditionalOnProperty(name = "error-tracker.capture-inbound-http-body", havingValue = "true")
    public FilterRegistrationBean<ErrorTrackerContentCachingFilter> errorTrackerContentCachingFilter() {
        var bean = new FilterRegistrationBean<>(new ErrorTrackerContentCachingFilter());
        bean.setOrder(Ordered.HIGHEST_PRECEDENCE);
        return bean;
    }

    @Configuration
    @ConditionalOnProperty(name = "error-tracker.http-interception-enabled", matchIfMissing = true)
    static class HttpInterceptionConfiguration {

        @Configuration
        @ConditionalOnClass(name = "org.springframework.web.client.RestTemplate")
        static class RestTemplateConfig {
            @Bean
            public RestTemplateCustomizer errorTrackerRestTemplateCustomizer(
                    ErrorTrackerProperties props, BodyMasker bodyMasker) {
                return restTemplate -> {
                    restTemplate.getInterceptors().add(new ErrorTrackerRestTemplateInterceptor(props, bodyMasker));
                    restTemplate.setErrorHandler(new ErrorTrackerResponseErrorHandler());
                };
            }
        }

        @Configuration
        @ConditionalOnClass(name = "org.springframework.web.reactive.function.client.WebClient")
        static class WebClientConfig {
            @Bean
            public ErrorTrackerWebClientFilter errorTrackerWebClientFilter(
                    ErrorTrackerProperties props, BodyMasker bodyMasker) {
                return new ErrorTrackerWebClientFilter(props, bodyMasker);
            }

            @Bean
            public org.springframework.boot.web.reactive.function.client.WebClientCustomizer errorTrackerWebClientCustomizer(
                    ErrorTrackerWebClientFilter filter) {
                return builder -> builder.filter(filter);
            }
        }

        @Configuration
        @ConditionalOnClass(name = "feign.codec.ErrorDecoder")
        static class FeignConfig {
            @Bean
            @ConditionalOnMissingBean(feign.codec.ErrorDecoder.class)
            public ErrorTrackerFeignErrorDecoder errorTrackerFeignErrorDecoder(
                    ErrorTrackerProperties props, BodyMasker bodyMasker) {
                return new ErrorTrackerFeignErrorDecoder(props, bodyMasker);
            }
        }
    }
}
