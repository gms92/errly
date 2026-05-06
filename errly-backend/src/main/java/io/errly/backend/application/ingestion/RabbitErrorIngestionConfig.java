package io.errly.backend.application.ingestion;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Map;

@Configuration
public class RabbitErrorIngestionConfig {

    private final String exchangeName;
    private final String errorQueueName;
    private final String errorDeadLetterQueueName;
    private final String errorRoutingKey;

    public RabbitErrorIngestionConfig(
            @Value("${errly.ingestion.rabbit.exchange}") String exchangeName,
            @Value("${errly.ingestion.rabbit.error-queue}") String errorQueueName,
            @Value("${errly.ingestion.rabbit.error-dlq}") String errorDeadLetterQueueName,
            @Value("${errly.ingestion.rabbit.error-routing-key}") String errorRoutingKey
    ) {
        this.exchangeName = exchangeName;
        this.errorQueueName = errorQueueName;
        this.errorDeadLetterQueueName = errorDeadLetterQueueName;
        this.errorRoutingKey = errorRoutingKey;
    }

    @Bean
    public DirectExchange errorIngestionExchange() {
        return new DirectExchange(exchangeName, true, false);
    }

    @Bean
    public Queue errorQueue() {
        return new Queue(errorQueueName, true, false, false, Map.of(
                "x-dead-letter-exchange", "",
                "x-dead-letter-routing-key", errorDeadLetterQueueName
        ));
    }

    @Bean
    public Queue errorDeadLetterQueue() {
        return new Queue(errorDeadLetterQueueName, true);
    }

    @Bean
    public Binding errorBinding(
            @Qualifier("errorQueue") Queue errorQueue,
            DirectExchange errorIngestionExchange
    ) {
        return BindingBuilder.bind(errorQueue).to(errorIngestionExchange).with(errorRoutingKey);
    }

    @Bean
    public Jackson2JsonMessageConverter rabbitMessageConverter() {
        return new Jackson2JsonMessageConverter();
    }
}
