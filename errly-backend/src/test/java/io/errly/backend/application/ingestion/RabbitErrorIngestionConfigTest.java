package io.errly.backend.application.ingestion;

import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;

import static org.assertj.core.api.Assertions.assertThat;

class RabbitErrorIngestionConfigTest {

    @Test
    void createsErrorIngestionTopologyAndJsonConverter() {
        RabbitErrorIngestionConfig config = new RabbitErrorIngestionConfig(
                "errly.ingestion",
                "errly.ingestion.error",
                "errly.ingestion.error.dlq",
                "ingestion.error"
        );

        DirectExchange exchange = config.errorIngestionExchange();
        Queue queue = config.errorQueue();
        Queue deadLetterQueue = config.errorDeadLetterQueue();
        Binding binding = config.errorBinding(queue, exchange);
        Jackson2JsonMessageConverter converter = config.rabbitMessageConverter();

        assertThat(exchange.getName()).isEqualTo("errly.ingestion");
        assertThat(queue.getName()).isEqualTo("errly.ingestion.error");
        assertThat(queue.isDurable()).isTrue();
        assertThat(queue.getArguments())
                .containsEntry("x-dead-letter-exchange", "")
                .containsEntry("x-dead-letter-routing-key", "errly.ingestion.error.dlq");
        assertThat(deadLetterQueue.getName()).isEqualTo("errly.ingestion.error.dlq");
        assertThat(deadLetterQueue.isDurable()).isTrue();
        assertThat(binding.getExchange()).isEqualTo("errly.ingestion");
        assertThat(binding.getDestination()).isEqualTo("errly.ingestion.error");
        assertThat(binding.getRoutingKey()).isEqualTo("ingestion.error");
        assertThat(converter).isNotNull();
    }
}
