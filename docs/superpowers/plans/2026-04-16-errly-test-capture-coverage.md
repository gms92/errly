# Errly Test Capture Coverage Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Build a new `errly-test` top-level package that measures first-wave SDK error-capture coverage with a shared harness, local collector, and Spring Boot 2/3 fixtures.

**Architecture:** The implementation adds a new Maven aggregator package dedicated to SDK coverage measurement. A shared harness owns the collector, scenario model, counting, and reporting, while Boot 2 and Boot 3 fixture apps generate deterministic failures for each pragmatic capture channel and point the Errly SDK at the local collector.

**Tech Stack:** Maven multi-module build, Java 17 for harness and Boot 3 fixture, Java 11 for Boot 2 compatibility, Spring Boot 2.7/3.2, JUnit 5, AssertJ, Spring Boot Test, `com.sun.net.httpserver.HttpServer`.

---

## File Structure

### New top-level package

- `errly-test/pom.xml`
  - Aggregator for all capture-coverage modules.
- `errly-test/errly-test-harness/pom.xml`
  - Shared harness dependencies and test plugins.
- `errly-test/errly-test-harness/src/main/java/io/errly/testharness/CaptureChannel.java`
  - Enum for V1 coverage channels.
- `errly-test/errly-test-harness/src/main/java/io/errly/testharness/ScenarioDefinition.java`
  - Immutable scenario model with ids, fixture, channel, expected count, and timeout.
- `errly-test/errly-test-harness/src/main/java/io/errly/testharness/CapturedEvent.java`
  - Raw captured event model stored by the collector.
- `errly-test/errly-test-harness/src/main/java/io/errly/testharness/TestCollectorServer.java`
  - Lightweight local HTTP collector for SDK payloads.
- `errly-test/errly-test-harness/src/main/java/io/errly/testharness/ScenarioResult.java`
  - Per-scenario result model with expected, received, missed, and failure reason.
- `errly-test/errly-test-harness/src/main/java/io/errly/testharness/CoverageReport.java`
  - Aggregate report model containing overall, fixture, and channel metrics.
- `errly-test/errly-test-harness/src/main/java/io/errly/testharness/CoverageCalculator.java`
  - Score calculation logic.
- `errly-test/errly-test-harness/src/main/java/io/errly/testharness/CoverageReportWriter.java`
  - Console and JSON serialization for results.
- `errly-test/errly-test-harness/src/test/java/io/errly/testharness/TestCollectorServerTest.java`
  - Collector acceptance and event matching tests.
- `errly-test/errly-test-harness/src/test/java/io/errly/testharness/CoverageCalculatorTest.java`
  - Score aggregation tests.
- `errly-test/errly-test-harness/src/test/java/io/errly/testharness/CoverageReportWriterTest.java`
  - JSON and console report tests.

### Spring Boot 3 fixture

- `errly-test/errly-test-spring-boot3/pom.xml`
  - Boot 3 fixture dependencies, including `errly-spring-boot3`.
- `errly-test/errly-test-spring-boot3/src/main/java/io/errly/testfixture/boot3/Boot3FixtureApplication.java`
  - Fixture app entrypoint.
- `errly-test/errly-test-spring-boot3/src/main/java/io/errly/testfixture/boot3/Boot3CoverageController.java`
  - Trigger endpoints for `http_mvc`, `manual_capture`, `uncaught_thread`, `executor`, and optional orchestration endpoints.
- `errly-test/errly-test-spring-boot3/src/main/java/io/errly/testfixture/boot3/Boot3AsyncService.java`
  - `@Async` failure trigger.
- `errly-test/errly-test-spring-boot3/src/main/java/io/errly/testfixture/boot3/Boot3ScheduledService.java`
  - Scheduled failure trigger with latch/flag gating.
- `errly-test/errly-test-spring-boot3/src/main/resources/application.properties`
  - Test-friendly defaults and placeholder properties for collector URL.
- `errly-test/errly-test-spring-boot3/src/test/java/io/errly/testfixture/boot3/Boot3CoverageFixtureTest.java`
  - End-to-end fixture coverage run against the harness collector.

### Spring Boot 2 fixture

- `errly-test/errly-test-spring-boot2/pom.xml`
  - Boot 2 fixture dependencies, including `errly-spring-boot2`.
- `errly-test/errly-test-spring-boot2/src/main/java/io/errly/testfixture/boot2/Boot2FixtureApplication.java`
  - Fixture app entrypoint.
- `errly-test/errly-test-spring-boot2/src/main/java/io/errly/testfixture/boot2/Boot2CoverageController.java`
  - Trigger endpoints mirroring the Boot 3 fixture.
- `errly-test/errly-test-spring-boot2/src/main/java/io/errly/testfixture/boot2/Boot2AsyncService.java`
  - `@Async` failure trigger.
- `errly-test/errly-test-spring-boot2/src/main/java/io/errly/testfixture/boot2/Boot2ScheduledService.java`
  - Scheduled failure trigger with latch/flag gating.
- `errly-test/errly-test-spring-boot2/src/main/resources/application.properties`
  - Test-friendly defaults and collector placeholders.
- `errly-test/errly-test-spring-boot2/src/test/java/io/errly/testfixture/boot2/Boot2CoverageFixtureTest.java`
  - End-to-end fixture coverage run against the harness collector.

### Optional supporting SDK files likely touched

- `errly-java/errly-spring/src/main/java/io/errly/ErrlyProperties.java`
  - Add any test-only property needed to inject fixture metadata cleanly.
- `errly-java/errly-core/src/main/java/io/errly/ErrorPayload.java`
  - Only if needed to carry a stable scenario marker without overloading existing fields.
- `errly-java/errly-core/src/main/java/io/errly/ErrorSender.java`
  - Only if tests reveal a harness-integration gap around deterministic delivery in the fixture environment.

## Task 1: Create The `errly-test` Maven Structure

**Files:**
- Create: `errly-test/pom.xml`
- Create: `errly-test/errly-test-harness/pom.xml`
- Create: `errly-test/errly-test-spring-boot2/pom.xml`
- Create: `errly-test/errly-test-spring-boot3/pom.xml`
- Modify: `.gitignore`

- [ ] **Step 1: Write the failing structure test by asking Maven to resolve the new modules**

Run:

```bash
cd /home/lelouch/Área\ de\ trabalho/MyProjects/errly/errly-test && mvn -q test
```

Expected: FAIL with `No such file or directory` or missing POM/module errors because `errly-test` does not exist yet.

- [ ] **Step 2: Create the top-level aggregator POM**

```xml
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0"
         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
         xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 http://maven.apache.org/xsd/maven-4.0.0.xsd">
    <modelVersion>4.0.0</modelVersion>

    <groupId>io.errly</groupId>
    <artifactId>errly-test</artifactId>
    <version>0.1.0-SNAPSHOT</version>
    <packaging>pom</packaging>

    <modules>
        <module>errly-test-harness</module>
        <module>errly-test-spring-boot2</module>
        <module>errly-test-spring-boot3</module>
    </modules>

    <properties>
        <maven.compiler.release>17</maven.compiler.release>
        <project.build.sourceEncoding>UTF-8</project.build.sourceEncoding>
        <spring-boot2.version>2.7.18</spring-boot2.version>
        <spring-boot3.version>3.2.0</spring-boot3.version>
        <junit.version>5.10.1</junit.version>
    </properties>
    
    <dependencyManagement>
        <dependencies>
            <dependency>
                <groupId>org.junit</groupId>
                <artifactId>junit-bom</artifactId>
                <version>${junit.version}</version>
                <type>pom</type>
                <scope>import</scope>
            </dependency>
        </dependencies>
    </dependencyManagement>
</project>
```

- [ ] **Step 3: Create minimal child module POMs**

```xml
<project xmlns="http://maven.apache.org/POM/4.0.0"
         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
         xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 http://maven.apache.org/xsd/maven-4.0.0.xsd">
    <modelVersion>4.0.0</modelVersion>
    <parent>
        <groupId>io.errly</groupId>
        <artifactId>errly-test</artifactId>
        <version>0.1.0-SNAPSHOT</version>
    </parent>
    <artifactId>errly-test-harness</artifactId>
    <dependencies>
        <dependency>
            <groupId>org.junit.jupiter</groupId>
            <artifactId>junit-jupiter</artifactId>
            <scope>test</scope>
        </dependency>
        <dependency>
            <groupId>org.assertj</groupId>
            <artifactId>assertj-core</artifactId>
            <version>3.24.2</version>
            <scope>test</scope>
        </dependency>
    </dependencies>
</project>
```

```xml
<project xmlns="http://maven.apache.org/POM/4.0.0"
         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
         xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 http://maven.apache.org/xsd/maven-4.0.0.xsd">
    <modelVersion>4.0.0</modelVersion>
    <parent>
        <groupId>io.errly</groupId>
        <artifactId>errly-test</artifactId>
        <version>0.1.0-SNAPSHOT</version>
    </parent>
    <artifactId>errly-test-spring-boot3</artifactId>
    <dependencies>
        <dependency>
            <groupId>io.errly</groupId>
            <artifactId>errly-test-harness</artifactId>
            <version>${project.version}</version>
        </dependency>
        <dependency>
            <groupId>io.errly</groupId>
            <artifactId>errly-spring-boot3</artifactId>
            <version>${project.version}</version>
        </dependency>
    </dependencies>
</project>
```

```xml
<project xmlns="http://maven.apache.org/POM/4.0.0"
         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
         xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 http://maven.apache.org/xsd/maven-4.0.0.xsd">
    <modelVersion>4.0.0</modelVersion>
    <parent>
        <groupId>io.errly</groupId>
        <artifactId>errly-test</artifactId>
        <version>0.1.0-SNAPSHOT</version>
    </parent>
    <artifactId>errly-test-spring-boot2</artifactId>
    <properties>
        <maven.compiler.release>11</maven.compiler.release>
    </properties>
    <dependencies>
        <dependency>
            <groupId>io.errly</groupId>
            <artifactId>errly-test-harness</artifactId>
            <version>${project.version}</version>
        </dependency>
        <dependency>
            <groupId>io.errly</groupId>
            <artifactId>errly-spring-boot2</artifactId>
            <version>${project.version}</version>
        </dependency>
    </dependencies>
</project>
```

- [ ] **Step 4: Add ignore rules for harness outputs if needed**

```gitignore
errly-test/**/target/
errly-test/report-output/
```

- [ ] **Step 5: Run Maven again to verify the new structure is valid**

Run:

```bash
cd /home/lelouch/Área\ de\ trabalho/MyProjects/errly/errly-test && mvn -q test
```

Expected: PASS or fail later due to missing source files, but no missing-module/POM errors.

- [ ] **Step 6: Commit**

```bash
git add .gitignore errly-test/pom.xml errly-test/errly-test-harness/pom.xml errly-test/errly-test-spring-boot2/pom.xml errly-test/errly-test-spring-boot3/pom.xml
git commit -m "add errly-test module structure"
```

## Task 2: Build The Harness Core Models And Calculator

**Files:**
- Create: `errly-test/errly-test-harness/src/main/java/io/errly/testharness/CaptureChannel.java`
- Create: `errly-test/errly-test-harness/src/main/java/io/errly/testharness/ScenarioDefinition.java`
- Create: `errly-test/errly-test-harness/src/main/java/io/errly/testharness/ScenarioResult.java`
- Create: `errly-test/errly-test-harness/src/main/java/io/errly/testharness/CoverageReport.java`
- Create: `errly-test/errly-test-harness/src/main/java/io/errly/testharness/CoverageCalculator.java`
- Test: `errly-test/errly-test-harness/src/test/java/io/errly/testharness/CoverageCalculatorTest.java`

- [ ] **Step 1: Write the failing calculator test**

```java
package io.errly.testharness;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;

class CoverageCalculatorTest {

    @Test
    void calculatesOverallFixtureAndChannelCoverage() {
        ScenarioDefinition httpScenario = new ScenarioDefinition(
                "http-1", "spring-boot3", CaptureChannel.HTTP_MVC, 10, Duration.ofSeconds(2));
        ScenarioDefinition asyncScenario = new ScenarioDefinition(
                "async-1", "spring-boot3", CaptureChannel.ASYNC, 10, Duration.ofSeconds(2));

        List<ScenarioResult> results = List.of(
                ScenarioResult.completed(httpScenario, 10),
                ScenarioResult.completed(asyncScenario, 6));

        CoverageReport report = CoverageCalculator.calculate(results);

        assertThat(report.overallReceived()).isEqualTo(16);
        assertThat(report.overallExpected()).isEqualTo(20);
        assertThat(report.overallCoverage()).isEqualTo("80%");
        assertThat(report.fixtureCoverage().get("spring-boot3")).isEqualTo("80%");
        assertThat(report.channelCoverage().get("http_mvc")).isEqualTo("100%");
        assertThat(report.channelCoverage().get("async")).isEqualTo("60%");
    }
}
```

- [ ] **Step 2: Run the test to verify it fails**

Run:

```bash
cd /home/lelouch/Área\ de\ trabalho/MyProjects/errly/errly-test && mvn -q -pl errly-test-harness -Dtest=CoverageCalculatorTest test
```

Expected: FAIL with missing classes such as `CaptureChannel` or `CoverageCalculator`.

- [ ] **Step 3: Write the minimal harness models and calculator**

```java
package io.errly.testharness;

public enum CaptureChannel {
    HTTP_MVC("http_mvc"),
    MANUAL_CAPTURE("manual_capture"),
    UNCAUGHT_THREAD("uncaught_thread"),
    ASYNC("async"),
    EXECUTOR("executor"),
    SCHEDULED("scheduled");

    private final String key;

    CaptureChannel(String key) {
        this.key = key;
    }

    public String key() {
        return key;
    }
}
```

```java
package io.errly.testharness;

import java.time.Duration;

public record ScenarioDefinition(
        String id,
        String fixture,
        CaptureChannel channel,
        int expectedEvents,
        Duration timeout) {
}
```

```java
package io.errly.testharness;

public record ScenarioResult(
        ScenarioDefinition scenario,
        int receivedEvents,
        String failureReason) {

    public static ScenarioResult completed(ScenarioDefinition scenario, int receivedEvents) {
        return new ScenarioResult(scenario, receivedEvents, null);
    }

    public int missedEvents() {
        return Math.max(0, scenario.expectedEvents() - receivedEvents);
    }
}
```

```java
package io.errly.testharness;

import java.util.Map;

public record CoverageReport(
        int overallExpected,
        int overallReceived,
        String overallCoverage,
        Map<String, String> fixtureCoverage,
        Map<String, String> channelCoverage) {
}
```

```java
package io.errly.testharness;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class CoverageCalculator {

    private CoverageCalculator() {
    }

    public static CoverageReport calculate(List<ScenarioResult> results) {
        int expected = results.stream().mapToInt(r -> r.scenario().expectedEvents()).sum();
        int received = results.stream().mapToInt(ScenarioResult::receivedEvents).sum();

        Map<String, int[]> fixtureTotals = new LinkedHashMap<>();
        Map<String, int[]> channelTotals = new LinkedHashMap<>();

        for (ScenarioResult result : results) {
            fixtureTotals.computeIfAbsent(result.scenario().fixture(), ignored -> new int[2]);
            fixtureTotals.get(result.scenario().fixture())[0] += result.scenario().expectedEvents();
            fixtureTotals.get(result.scenario().fixture())[1] += result.receivedEvents();

            channelTotals.computeIfAbsent(result.scenario().channel().key(), ignored -> new int[2]);
            channelTotals.get(result.scenario().channel().key())[0] += result.scenario().expectedEvents();
            channelTotals.get(result.scenario().channel().key())[1] += result.receivedEvents();
        }

        return new CoverageReport(
                expected,
                received,
                formatCoverage(received, expected),
                formatTotals(fixtureTotals),
                formatTotals(channelTotals));
    }

    private static Map<String, String> formatTotals(Map<String, int[]> totals) {
        Map<String, String> formatted = new LinkedHashMap<>();
        totals.forEach((key, value) -> formatted.put(key, formatCoverage(value[1], value[0])));
        return formatted;
    }

    private static String formatCoverage(int received, int expected) {
        if (expected == 0) {
            return "0%";
        }
        return Math.round((received * 100.0f) / expected) + "%";
    }
}
```

- [ ] **Step 4: Run the test to verify it passes**

Run:

```bash
cd /home/lelouch/Área\ de\ trabalho/MyProjects/errly/errly-test && mvn -q -pl errly-test-harness -Dtest=CoverageCalculatorTest test
```

Expected: PASS with `CoverageCalculatorTest`.

- [ ] **Step 5: Commit**

```bash
git add errly-test/errly-test-harness/src/main/java/io/errly/testharness/CaptureChannel.java errly-test/errly-test-harness/src/main/java/io/errly/testharness/ScenarioDefinition.java errly-test/errly-test-harness/src/main/java/io/errly/testharness/ScenarioResult.java errly-test/errly-test-harness/src/main/java/io/errly/testharness/CoverageReport.java errly-test/errly-test-harness/src/main/java/io/errly/testharness/CoverageCalculator.java errly-test/errly-test-harness/src/test/java/io/errly/testharness/CoverageCalculatorTest.java
git commit -m "add harness coverage calculation"
```

## Task 3: Add The Local Collector And Report Writer

**Files:**
- Create: `errly-test/errly-test-harness/src/main/java/io/errly/testharness/CapturedEvent.java`
- Create: `errly-test/errly-test-harness/src/main/java/io/errly/testharness/TestCollectorServer.java`
- Create: `errly-test/errly-test-harness/src/main/java/io/errly/testharness/CoverageReportWriter.java`
- Test: `errly-test/errly-test-harness/src/test/java/io/errly/testharness/TestCollectorServerTest.java`
- Test: `errly-test/errly-test-harness/src/test/java/io/errly/testharness/CoverageReportWriterTest.java`

- [ ] **Step 1: Write the failing collector test**

```java
package io.errly.testharness;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;

class TestCollectorServerTest {

    @Test
    void storesEventsAndMatchesByScenarioMarker() throws Exception {
        try (TestCollectorServer collector = TestCollectorServer.startRandomPort()) {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(collector.baseUrl() + "/api/errors"))
                    .header("Content-Type", "application/json")
                    .header("X-API-Key", "test-key")
                    .POST(HttpRequest.BodyPublishers.ofString("{\"message\":\"scenario:http_mvc_unhandled\"}"))
                    .build();

            HttpResponse<String> response = HttpClient.newHttpClient()
                    .send(request, HttpResponse.BodyHandlers.ofString());

            assertThat(response.statusCode()).isEqualTo(202);
            assertThat(collector.countByMarker("scenario:http_mvc_unhandled")).isEqualTo(1);
        }
    }
}
```

- [ ] **Step 2: Run the test to verify it fails**

Run:

```bash
cd /home/lelouch/Área\ de\ trabalho/MyProjects/errly/errly-test && mvn -q -pl errly-test-harness -Dtest=TestCollectorServerTest test
```

Expected: FAIL with missing `TestCollectorServer`.

- [ ] **Step 3: Implement the collector and report writer minimally**

```java
package io.errly.testharness;

public record CapturedEvent(String body) {

    public boolean containsMarker(String marker) {
        return body != null && body.contains(marker);
    }
}
```

```java
package io.errly.testharness;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;

public final class TestCollectorServer implements AutoCloseable {

    private final HttpServer server;
    private final List<CapturedEvent> events = new CopyOnWriteArrayList<>();

    private TestCollectorServer(HttpServer server) {
        this.server = server;
    }

    public static TestCollectorServer startRandomPort() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
            TestCollectorServer collector = new TestCollectorServer(server);
            server.createContext("/api/errors", collector::handle);
            server.setExecutor(Executors.newCachedThreadPool());
            server.start();
            return collector;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public String baseUrl() {
        return "http://localhost:" + server.getAddress().getPort();
    }

    public void reset() {
        events.clear();
    }

    public int countByMarker(String marker) {
        return (int) events.stream().filter(event -> event.containsMarker(marker)).count();
    }

    private void handle(HttpExchange exchange) throws IOException {
        String body;
        try (InputStream stream = exchange.getRequestBody()) {
            body = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
        events.add(new CapturedEvent(body));
        exchange.sendResponseHeaders(202, -1);
        exchange.close();
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
```

```java
package io.errly.testharness;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

public final class CoverageReportWriter {

    private static final ObjectMapper MAPPER = new ObjectMapper().registerModule(new JavaTimeModule());

    private CoverageReportWriter() {
    }

    public static String toJson(CoverageReport report) throws Exception {
        return MAPPER.writeValueAsString(report);
    }

    public static String toConsole(CoverageReport report) {
        return "overall: " + report.overallReceived() + "/" + report.overallExpected() + " = " + report.overallCoverage();
    }
}
```

- [ ] **Step 4: Add report-writer test coverage**

```java
package io.errly.testharness;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;

class CoverageReportWriterTest {

    @Test
    void writesJsonAndConsoleSummary() throws Exception {
        CoverageReport report = new CoverageReport(20, 16, "80%", Map.of("spring-boot3", "80%"), Map.of("async", "60%"));

        assertThat(CoverageReportWriter.toJson(report)).contains("\"overallCoverage\":\"80%\"");
        assertThat(CoverageReportWriter.toConsole(report)).contains("16/20").contains("80%");
    }
}
```

- [ ] **Step 5: Run the harness tests to verify they pass**

Run:

```bash
cd /home/lelouch/Área\ de\ trabalho/MyProjects/errly/errly-test && mvn -q -pl errly-test-harness -Dtest=TestCollectorServerTest,CoverageReportWriterTest,CoverageCalculatorTest test
```

Expected: PASS with the three harness tests.

- [ ] **Step 6: Commit**

```bash
git add errly-test/errly-test-harness/src/main/java/io/errly/testharness/CapturedEvent.java errly-test/errly-test-harness/src/main/java/io/errly/testharness/TestCollectorServer.java errly-test/errly-test-harness/src/main/java/io/errly/testharness/CoverageReportWriter.java errly-test/errly-test-harness/src/test/java/io/errly/testharness/TestCollectorServerTest.java errly-test/errly-test-harness/src/test/java/io/errly/testharness/CoverageReportWriterTest.java
git commit -m "add errly test collector and reporting"
```

## Task 4: Implement The Spring Boot 3 Coverage Fixture

**Files:**
- Create: `errly-test/errly-test-spring-boot3/src/main/java/io/errly/testfixture/boot3/Boot3FixtureApplication.java`
- Create: `errly-test/errly-test-spring-boot3/src/main/java/io/errly/testfixture/boot3/Boot3CoverageController.java`
- Create: `errly-test/errly-test-spring-boot3/src/main/java/io/errly/testfixture/boot3/Boot3AsyncService.java`
- Create: `errly-test/errly-test-spring-boot3/src/main/java/io/errly/testfixture/boot3/Boot3ScheduledService.java`
- Create: `errly-test/errly-test-spring-boot3/src/main/resources/application.properties`
- Test: `errly-test/errly-test-spring-boot3/src/test/java/io/errly/testfixture/boot3/Boot3CoverageFixtureTest.java`

- [ ] **Step 1: Write the failing Boot 3 fixture test**

```java
package io.errly.testfixture.boot3;

import static org.assertj.core.api.Assertions.assertThat;

import io.errly.testharness.TestCollectorServer;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class Boot3CoverageFixtureTest {

    static TestCollectorServer collector = TestCollectorServer.startRandomPort();

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("errly.endpoint", () -> collector.baseUrl() + "/api/errors");
        registry.add("errly.api-key", () -> "test-key");
    }

    @LocalServerPort
    int port;

    @Test
    void httpMvcUnhandledScenarioProducesCollectorEvent() throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + port + "/coverage/http-mvc?marker=scenario:http_mvc_unhandled"))
                .GET()
                .build();

        HttpResponse<String> response = HttpClient.newHttpClient()
                .send(request, HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode()).isEqualTo(500);
        assertThat(collector.countByMarker("scenario:http_mvc_unhandled")).isEqualTo(1);
    }
}
```

- [ ] **Step 2: Run the test to verify it fails**

Run:

```bash
cd /home/lelouch/Área\ de\ trabalho/MyProjects/errly/errly-test && mvn -q -pl errly-test-spring-boot3 -Dtest=Boot3CoverageFixtureTest test
```

Expected: FAIL because the fixture app and trigger endpoints do not exist.

- [ ] **Step 3: Implement the minimal Boot 3 fixture**

```java
package io.errly.testfixture.boot3;

import io.errly.EnableErrly;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableErrly
@EnableAsync
@EnableScheduling
public class Boot3FixtureApplication {
    public static void main(String[] args) {
        SpringApplication.run(Boot3FixtureApplication.class, args);
    }
}
```

```java
package io.errly.testfixture.boot3;

import io.errly.ErrorPayload;
import io.errly.ErrorSender;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
class Boot3CoverageController {

    private final ErrorSender errorSender;
    private final Boot3AsyncService asyncService;
    private final Boot3ScheduledService scheduledService;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    Boot3CoverageController(ErrorSender errorSender, Boot3AsyncService asyncService, Boot3ScheduledService scheduledService) {
        this.errorSender = errorSender;
        this.asyncService = asyncService;
        this.scheduledService = scheduledService;
    }

    @GetMapping("/coverage/http-mvc")
    String httpMvc(@RequestParam String marker) {
        throw new IllegalStateException(marker);
    }

    @GetMapping("/coverage/manual")
    ResponseEntity<Void> manual(@RequestParam String marker) {
        errorSender.sendAsync(ErrorPayload.from(new IllegalStateException(marker)));
        return ResponseEntity.accepted().build();
    }

    @GetMapping("/coverage/uncaught-thread")
    ResponseEntity<Void> uncaughtThread(@RequestParam String marker) {
        new Thread(() -> { throw new IllegalStateException(marker); }).start();
        return ResponseEntity.accepted().build();
    }

    @GetMapping("/coverage/async")
    ResponseEntity<Void> async(@RequestParam String marker) {
        asyncService.fail(marker);
        return ResponseEntity.accepted().build();
    }

    @GetMapping("/coverage/executor")
    ResponseEntity<Void> executor(@RequestParam String marker) {
        executor.submit(() -> { throw new IllegalStateException(marker); });
        return ResponseEntity.accepted().build();
    }

    @GetMapping("/coverage/scheduled")
    ResponseEntity<Void> scheduled(@RequestParam String marker) {
        scheduledService.arm(marker);
        return ResponseEntity.accepted().build();
    }
}
```

```java
package io.errly.testfixture.boot3;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

@Service
class Boot3AsyncService {

    @Async
    public void fail(String marker) {
        throw new IllegalStateException(marker);
    }
}
```

```java
package io.errly.testfixture.boot3;

import java.util.concurrent.atomic.AtomicReference;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

@Service
class Boot3ScheduledService {

    private final AtomicReference<String> armedMarker = new AtomicReference<>();

    void arm(String marker) {
        armedMarker.set(marker);
    }

    @Scheduled(fixedDelay = 250)
    void run() {
        String marker = armedMarker.getAndSet(null);
        if (marker != null) {
            throw new IllegalStateException(marker);
        }
    }
}
```

```properties
server.port=0
errly.enabled=true
errly.endpoint=${ERRLY_TEST_COLLECTOR_URL:http://localhost:9999/api/errors}
errly.api-key=${ERRLY_TEST_API_KEY:test-key}
```

- [ ] **Step 4: Expand the Boot 3 test to cover all first-wave channels**

Add tests or a parameterized test that hits:

- `/coverage/manual`
- `/coverage/uncaught-thread`
- `/coverage/async`
- `/coverage/executor`
- `/coverage/scheduled`

Use marker strings:

```java
"scenario:manual_capture"
"scenario:uncaught_thread"
"scenario:async"
"scenario:executor"
"scenario:scheduled"
```

For each one, assert the collector eventually reaches count `1` using polling with a short timeout.

- [ ] **Step 5: Run the Boot 3 fixture test to verify it passes**

Run:

```bash
cd /home/lelouch/Área\ de\ trabalho/MyProjects/errly/errly-test && mvn -q -pl errly-test-spring-boot3 -Dtest=Boot3CoverageFixtureTest test
```

Expected: PASS for all six V1 channels, or a focused failure that reveals the current SDK gap to be addressed in later tasks.

- [ ] **Step 6: Commit**

```bash
git add errly-test/errly-test-spring-boot3/pom.xml errly-test/errly-test-spring-boot3/src/main/java/io/errly/testfixture/boot3/Boot3FixtureApplication.java errly-test/errly-test-spring-boot3/src/main/java/io/errly/testfixture/boot3/Boot3CoverageController.java errly-test/errly-test-spring-boot3/src/main/java/io/errly/testfixture/boot3/Boot3AsyncService.java errly-test/errly-test-spring-boot3/src/main/java/io/errly/testfixture/boot3/Boot3ScheduledService.java errly-test/errly-test-spring-boot3/src/main/resources/application.properties errly-test/errly-test-spring-boot3/src/test/java/io/errly/testfixture/boot3/Boot3CoverageFixtureTest.java
git commit -m "add boot3 capture coverage fixture"
```

## Task 5: Implement The Spring Boot 2 Coverage Fixture

**Files:**
- Create: `errly-test/errly-test-spring-boot2/src/main/java/io/errly/testfixture/boot2/Boot2FixtureApplication.java`
- Create: `errly-test/errly-test-spring-boot2/src/main/java/io/errly/testfixture/boot2/Boot2CoverageController.java`
- Create: `errly-test/errly-test-spring-boot2/src/main/java/io/errly/testfixture/boot2/Boot2AsyncService.java`
- Create: `errly-test/errly-test-spring-boot2/src/main/java/io/errly/testfixture/boot2/Boot2ScheduledService.java`
- Create: `errly-test/errly-test-spring-boot2/src/main/resources/application.properties`
- Test: `errly-test/errly-test-spring-boot2/src/test/java/io/errly/testfixture/boot2/Boot2CoverageFixtureTest.java`

- [ ] **Step 1: Write the failing Boot 2 fixture test**

Reuse the Boot 3 shape, adjusting imports for Boot 2:

```java
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class Boot2CoverageFixtureTest {

    static TestCollectorServer collector = TestCollectorServer.startRandomPort();

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("errly.endpoint", () -> collector.baseUrl() + "/api/errors");
        registry.add("errly.api-key", () -> "test-key");
    }

    @LocalServerPort
    int port;

    @Test
    void httpMvcUnhandledScenarioProducesCollectorEvent() {
        // same flow as Boot 3
    }
}
```

- [ ] **Step 2: Run the test to verify it fails**

Run:

```bash
cd /home/lelouch/Área\ de\ trabalho/MyProjects/errly/errly-test && mvn -q -pl errly-test-spring-boot2 -Dtest=Boot2CoverageFixtureTest test
```

Expected: FAIL because the Boot 2 fixture app and triggers do not exist.

- [ ] **Step 3: Implement the minimal Boot 2 fixture mirroring Boot 3**

Create the same endpoint set and trigger classes as Task 4, using Spring Boot 2 compatible imports and `@EnableErrly`.

Required trigger paths:

```text
/coverage/http-mvc
/coverage/manual
/coverage/uncaught-thread
/coverage/async
/coverage/executor
/coverage/scheduled
```

Required markers:

```text
scenario:http_mvc_unhandled
scenario:manual_capture
scenario:uncaught_thread
scenario:async
scenario:executor
scenario:scheduled
```

- [ ] **Step 4: Expand the Boot 2 test to assert all V1 channels**

Use the same polling approach as the Boot 3 test and assert one captured event per marker.

- [ ] **Step 5: Run the Boot 2 fixture test to verify it passes**

Run:

```bash
cd /home/lelouch/Área\ de\ trabalho/MyProjects/errly/errly-test && mvn -q -pl errly-test-spring-boot2 -Dtest=Boot2CoverageFixtureTest test
```

Expected: PASS for all implemented channels, or a focused failure showing a current SDK gap.

- [ ] **Step 6: Commit**

```bash
git add errly-test/errly-test-spring-boot2/pom.xml errly-test/errly-test-spring-boot2/src/main/java/io/errly/testfixture/boot2/Boot2FixtureApplication.java errly-test/errly-test-spring-boot2/src/main/java/io/errly/testfixture/boot2/Boot2CoverageController.java errly-test/errly-test-spring-boot2/src/main/java/io/errly/testfixture/boot2/Boot2AsyncService.java errly-test/errly-test-spring-boot2/src/main/java/io/errly/testfixture/boot2/Boot2ScheduledService.java errly-test/errly-test-spring-boot2/src/main/resources/application.properties errly-test/errly-test-spring-boot2/src/test/java/io/errly/testfixture/boot2/Boot2CoverageFixtureTest.java
git commit -m "add boot2 capture coverage fixture"
```

## Task 6: Add Scenario Runner And First Real Coverage Report

**Files:**
- Create: `errly-test/errly-test-harness/src/main/java/io/errly/testharness/FixtureRunner.java`
- Create: `errly-test/errly-test-harness/src/main/java/io/errly/testharness/ScenarioCatalog.java`
- Create: `errly-test/errly-test-harness/src/test/java/io/errly/testharness/FixtureRunnerTest.java`
- Modify: `errly-test/errly-test-spring-boot2/src/test/java/io/errly/testfixture/boot2/Boot2CoverageFixtureTest.java`
- Modify: `errly-test/errly-test-spring-boot3/src/test/java/io/errly/testfixture/boot3/Boot3CoverageFixtureTest.java`

- [ ] **Step 1: Write the failing fixture-runner test**

```java
package io.errly.testharness;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;

class FixtureRunnerTest {

    @Test
    void buildsScenarioResultsAndCoverageReport() {
        ScenarioDefinition scenario = new ScenarioDefinition(
                "http-1", "spring-boot3", CaptureChannel.HTTP_MVC, 1, Duration.ofSeconds(1));

        CoverageReport report = CoverageCalculator.calculate(List.of(ScenarioResult.completed(scenario, 1)));

        assertThat(report.overallCoverage()).isEqualTo("100%");
        assertThat(report.fixtureCoverage()).containsEntry("spring-boot3", "100%");
        assertThat(report.channelCoverage()).containsEntry("http_mvc", "100%");
    }
}
```

- [ ] **Step 2: Run the harness suite to verify any new runner API is missing**

Run:

```bash
cd /home/lelouch/Área\ de\ trabalho/MyProjects/errly/errly-test && mvn -q -pl errly-test-harness -Dtest=FixtureRunnerTest test
```

Expected: FAIL once `FixtureRunner` and `ScenarioCatalog` references are introduced.

- [ ] **Step 3: Implement scenario catalog and a minimal runner abstraction**

```java
package io.errly.testharness;

import java.time.Duration;
import java.util.List;

public final class ScenarioCatalog {

    private ScenarioCatalog() {
    }

    public static List<ScenarioDefinition> boot3Scenarios() {
        return List.of(
                new ScenarioDefinition("http_mvc_unhandled", "spring-boot3", CaptureChannel.HTTP_MVC, 1, Duration.ofSeconds(3)),
                new ScenarioDefinition("manual_capture", "spring-boot3", CaptureChannel.MANUAL_CAPTURE, 1, Duration.ofSeconds(3)),
                new ScenarioDefinition("uncaught_thread", "spring-boot3", CaptureChannel.UNCAUGHT_THREAD, 1, Duration.ofSeconds(3)),
                new ScenarioDefinition("async", "spring-boot3", CaptureChannel.ASYNC, 1, Duration.ofSeconds(3)),
                new ScenarioDefinition("executor", "spring-boot3", CaptureChannel.EXECUTOR, 1, Duration.ofSeconds(3)),
                new ScenarioDefinition("scheduled", "spring-boot3", CaptureChannel.SCHEDULED, 1, Duration.ofSeconds(3))
        );
    }
}
```

```java
package io.errly.testharness;

import java.time.Instant;
import java.util.List;

public final class FixtureRunner {

    private FixtureRunner() {
    }

    public static CoverageReport run(List<ScenarioResult> results) {
        return CoverageCalculator.calculate(results);
    }

    public static String jsonReport(List<ScenarioResult> results) throws Exception {
        return CoverageReportWriter.toJson(run(results));
    }

    public static String consoleReport(List<ScenarioResult> results) {
        return Instant.now() + System.lineSeparator() + CoverageReportWriter.toConsole(run(results));
    }
}
```

- [ ] **Step 4: Make the Boot 2 and Boot 3 fixture tests emit real reports**

At the end of each fixture test class, aggregate the scenario results and assert:

```java
CoverageReport report = FixtureRunner.run(results);

assertThat(report.overallExpected()).isEqualTo(6);
assertThat(report.fixtureCoverage()).containsKey("spring-boot3");
assertThat(FixtureRunner.consoleReport(results)).contains("overall");
assertThat(FixtureRunner.jsonReport(results)).contains("\"overallCoverage\"");
```

- [ ] **Step 5: Run both fixture suites and the harness suite**

Run:

```bash
cd /home/lelouch/Área\ de\ trabalho/MyProjects/errly/errly-test && mvn -q test
```

Expected: PASS with harness tests plus Boot 2 and Boot 3 fixture coverage tests, producing the first baseline coverage report.

- [ ] **Step 6: Commit**

```bash
git add errly-test/errly-test-harness/src/main/java/io/errly/testharness/FixtureRunner.java errly-test/errly-test-harness/src/main/java/io/errly/testharness/ScenarioCatalog.java errly-test/errly-test-harness/src/test/java/io/errly/testharness/FixtureRunnerTest.java errly-test/errly-test-spring-boot2/src/test/java/io/errly/testfixture/boot2/Boot2CoverageFixtureTest.java errly-test/errly-test-spring-boot3/src/test/java/io/errly/testfixture/boot3/Boot3CoverageFixtureTest.java
git commit -m "add first capture coverage baseline"
```

## Task 7: Fix Immediate SDK Gaps Required By The Harness

**Files:**
- Modify: `errly-java/errly-spring/src/main/java/io/errly/ErrlyProperties.java`
- Modify: `errly-java/errly-core/src/main/java/io/errly/ErrorSender.java`
- Modify: `errly-java/errly-core/src/main/java/io/errly/ErrorPayload.java`
- Modify: corresponding unit tests under `errly-java/errly-core/src/test/java/io/errly/` and `errly-java/errly-spring/src/test/java/io/errly/`

- [ ] **Step 1: Write the failing SDK regression test only for the gap exposed by the harness**

Examples:

- if the endpoint default is still wrong, add:

```java
assertThat(new ErrlyProperties().getEndpoint()).isEqualTo("https://api.errly.io/api/errors");
```

- if deterministic marker propagation is missing, add:

```java
ErrorPayload payload = ErrorPayload.from(new IllegalStateException("scenario:http_mvc_unhandled"));
assertThat(payload.getMessage()).contains("scenario:http_mvc_unhandled");
```

- if sender behavior breaks local collector tests, add:

```java
sender.sendAsync(payload);
await().atMost(Duration.ofSeconds(2)).untilAsserted(() -> assertThat(server.count()).isEqualTo(1));
```

- [ ] **Step 2: Run the narrow SDK test to verify it fails**

Run the exact module test impacted by the harness gap, for example:

```bash
cd /home/lelouch/Área\ de\ trabalho/MyProjects/errly/errly-java && mvn -q -pl errly-core -Dtest=ErrorSenderTest test
```

Expected: FAIL for the concrete harness-discovered gap.

- [ ] **Step 3: Implement the minimal SDK change**

Only apply the smallest change needed to make the harness deterministic and correct.

Examples:

```java
private String endpoint = "https://api.errly.io/api/errors";
```

or

```java
if (apiKey == null || apiKey.isBlank()) {
    return;
}
```

or

```java
payload.setMessage(markerAwareMessage);
```

- [ ] **Step 4: Run the affected SDK test and then the full `errly-test` suite**

Run:

```bash
cd /home/lelouch/Área\ de\ trabalho/MyProjects/errly/errly-java && mvn -q test
cd /home/lelouch/Área\ de\ trabalho/MyProjects/errly/errly-test && mvn -q test
```

Expected: PASS for the SDK regression test and the coverage harness suite.

- [ ] **Step 5: Commit**

```bash
git add errly-java errly-test
git commit -m "fix sdk gaps exposed by coverage harness"
```

## Task 8: Final Verification And Developer Documentation

**Files:**
- Modify: `docs/superpowers/specs/2026-04-16-errly-test-capture-coverage-design.md` only if implementation diverged materially
- Create: `errly-test/README.md`

- [ ] **Step 1: Write the failing documentation expectation by checking the package has no usage guide**

Run:

```bash
test -f /home/lelouch/Área\ de\ trabalho/MyProjects/errly/errly-test/README.md
```

Expected: FAIL because the README does not exist yet.

- [ ] **Step 2: Add a short README for running the harness**

```md
# errly-test

Capture coverage harness for the Errly Java SDK.

## Modules

- `errly-test-harness`
- `errly-test-spring-boot2`
- `errly-test-spring-boot3`

## Run

```bash
cd errly-test
mvn test
```

## Output

The suite prints:

- overall coverage
- channel coverage
- fixture coverage
- scenario details
```

- [ ] **Step 3: Run the full verification suite**

Run:

```bash
cd /home/lelouch/Área\ de\ trabalho/MyProjects/errly/errly-test && mvn -q test
cd /home/lelouch/Área\ de\ trabalho/MyProjects/errly/errly-java && mvn -q test
```

Expected: PASS for both `errly-test` and `errly-java`.

- [ ] **Step 4: Commit**

```bash
git add errly-test/README.md
git commit -m "document errly test coverage harness"
```

## Self-Review

Spec coverage:

- New top-level `errly-test` package: covered by Task 1.
- Shared harness, collector, event correlation, score calculation: covered by Tasks 2 and 3.
- Spring Boot 2 and Spring Boot 3 fixtures: covered by Tasks 4 and 5.
- Overall, channel, fixture, and scenario reporting: covered by Task 6.
- SDK contract assumptions and gaps discovered by the harness: covered by Task 7.
- Run instructions and sustained usability: covered by Task 8.

Placeholder scan:

- Removed vague “implement later” language from tasks.
- Each task includes concrete file paths, commands, and code skeletons.

Type consistency:

- Channel keys match the spec: `http_mvc`, `manual_capture`, `uncaught_thread`, `async`, `executor`, `scheduled`.
- Shared harness types are introduced before runner and fixture tasks rely on them.
