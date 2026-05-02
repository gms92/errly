package io.errly.testfixture.boot3;

import static org.assertj.core.api.Assertions.assertThat;

import io.errly.EnableErrly;
import io.errly.testharness.CaptureChannel;
import io.errly.testharness.FixtureRunner;
import io.errly.testharness.ScenarioDefinition;
import io.errly.testharness.ScenarioResult;
import io.errly.testharness.TestCollectorServer;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.test.EmbeddedKafkaBroker;
import org.springframework.kafka.test.utils.ContainerTestUtils;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(
        classes = Boot3KafkaCoverageTest.KafkaTestApp.class,
        webEnvironment = SpringBootTest.WebEnvironment.NONE)
@EmbeddedKafka(partitions = 1, topics = {Boot3KafkaCoverageTest.TOPIC})
@DirtiesContext
class Boot3KafkaCoverageTest {

    static final String TOPIC = "errly-kafka-test";
    private static final String MARKER = "scenario:kafka_consumer";
    private static final TestCollectorServer COLLECTOR = TestCollectorServer.startRandomPort();

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("errly.endpoint", () -> COLLECTOR.baseUrl() + "/api/errors");
        registry.add("errly.api-key", () -> "test-key");
    }

    @Configuration
    @EnableAutoConfiguration
    @EnableErrly
    static class KafkaTestApp {
        @Bean
        KafkaConsumerFixture kafkaConsumerFixture() {
            return new KafkaConsumerFixture();
        }
    }

    static class KafkaConsumerFixture {
        @KafkaListener(topics = TOPIC, groupId = "errly-test-group")
        public void consume(String message) {
            throw new IllegalStateException(message);
        }
    }

    @Autowired
    KafkaTemplate<String, String> kafkaTemplate;

    @Autowired
    KafkaListenerEndpointRegistry kafkaListenerEndpointRegistry;

    @Autowired
    EmbeddedKafkaBroker embeddedKafkaBroker;

    @AfterAll
    static void closeCollector() {
        COLLECTOR.close();
    }

    @Test
    void kafkaConsumerErrorIsCaptured() throws Exception {
        COLLECTOR.reset();
        ScenarioDefinition scenario = new ScenarioDefinition(
                "kafka_consumer", "spring-boot3", CaptureChannel.KAFKA_CONSUMER, 1, Duration.ofSeconds(20));

        kafkaListenerEndpointRegistry.getListenerContainers()
                .forEach(container -> ContainerTestUtils.waitForAssignment(
                        container, embeddedKafkaBroker.getPartitionsPerTopic()));

        kafkaTemplate.send(TOPIC, MARKER).get(5, TimeUnit.SECONDS);

        ScenarioResult result = FixtureRunner.awaitScenario(
                scenario, () -> COLLECTOR.countByMarker(MARKER));

        assertThat(result.receivedEvents()).isGreaterThanOrEqualTo(1);
    }
}
