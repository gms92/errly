package io.errly;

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
@EnableConfigurationProperties(ErrlyProperties.class)
public class ErrlyAutoConfiguration {

    @Bean
    public ErrorSender errorSender(ErrlyProperties props) {
        return new ErrorSender(props.getEndpoint(), props.getApiKey());
    }

    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = "errly", name = {"enabled", "tracked-methods-enabled"}, havingValue = "true", matchIfMissing = true)
    public TrackedMethodSender trackedMethodSender(ErrlyProperties props) {
        return new TrackedMethodSender(props.getTrackedMethodEndpoint(), props.getApiKey());
    }

    @Bean
    public BodyMasker bodyMasker(ErrlyProperties props) {
        return new BodyMasker(props);
    }

    @Bean
    public ErrlyExceptionHandler errlyExceptionHandler(ErrorSender sender, BodyMasker bodyMasker, ErrlyProperties props) {
        return new ErrlyExceptionHandler(sender, bodyMasker, props);
    }

    @Bean
    @ConditionalOnProperty(name = "errly.capture-uncaught-exceptions", matchIfMissing = true)
    public ErrlyUncaughtExceptionHandler errlyUncaughtExceptionHandler(ErrorSender sender, ErrlyProperties props) {
        return new ErrlyUncaughtExceptionHandler(sender, props);
    }

    @Bean
    @ConditionalOnProperty(name = "errly.capture-inbound-http-body", havingValue = "true")
    public FilterRegistrationBean<ErrlyContentCachingFilter> errlyContentCachingFilter() {
        var bean = new FilterRegistrationBean<>(new ErrlyContentCachingFilter());
        bean.setOrder(Ordered.HIGHEST_PRECEDENCE);
        return bean;
    }

    @Configuration
    @ConditionalOnClass(name = {
        "org.aspectj.lang.annotation.Aspect",
        "org.aspectj.lang.ProceedingJoinPoint"
    })
    @ConditionalOnProperty(prefix = "errly", name = {"enabled", "tracked-methods-enabled"}, havingValue = "true", matchIfMissing = true)
    static class TrackedMethodAopConfiguration {

        @Bean
        @ConditionalOnMissingBean
        public ErrlyTrackAspect errlyTrackAspect(TrackedMethodSender sender, ErrlyProperties props) {
            return new ErrlyTrackAspect(sender, props);
        }
    }

    @Configuration
    @ConditionalOnProperty(name = "errly.http-interception-enabled", matchIfMissing = true)
    static class HttpInterceptionConfiguration {
        @Configuration
        @ConditionalOnClass(name = "org.springframework.web.client.RestTemplate")
        static class RestTemplateConfig {
            @Bean
            public RestTemplateCustomizer errlyRestTemplateCustomizer(
                    ErrlyProperties props, BodyMasker bodyMasker) {
                return restTemplate -> {
                    restTemplate.getInterceptors().add(new ErrlyRestTemplateInterceptor(props, bodyMasker));
                    restTemplate.setErrorHandler(new ErrlyResponseErrorHandler());
                };
            }
        }

        @Configuration
        @ConditionalOnClass(name = "org.springframework.web.reactive.function.client.WebClient")
        static class WebClientConfig {
            @Bean
            public ErrlyWebClientFilter errlyWebClientFilter(
                    ErrlyProperties props, BodyMasker bodyMasker) {
                return new ErrlyWebClientFilter(props, bodyMasker);
            }

            @Bean
            public org.springframework.boot.web.reactive.function.client.WebClientCustomizer errlyWebClientCustomizer(
                    ErrlyWebClientFilter filter) {
                return builder -> builder.filter(filter);
            }
        }

        @Configuration
        @ConditionalOnClass(name = "feign.codec.ErrorDecoder")
        static class FeignConfig {
            @Bean
            @ConditionalOnMissingBean(feign.codec.ErrorDecoder.class)
            public ErrlyFeignErrorDecoder errlyFeignErrorDecoder(
                    ErrlyProperties props, BodyMasker bodyMasker) {
                return new ErrlyFeignErrorDecoder(props, bodyMasker);
            }
        }
    }
}
