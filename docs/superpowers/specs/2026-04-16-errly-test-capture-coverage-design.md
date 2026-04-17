# Errly Test Capture Coverage Design

## Goal

Create a new top-level package, `errly-test`, that measures how much of the first pragmatic wave of Java error capture is actually covered by the Errly SDK.

This package exists to answer one question with evidence:

`How many of the expected errors for each supported capture channel are received by the SDK collector end-to-end?`

The first version targets SDK capture coverage only. It does not measure backend persistence, deduplication, authentication, or dashboard behavior.

## Scope

The initial scope covers:

- Spring Boot 2 fixture
- Spring Boot 3 fixture
- A shared test harness
- A local HTTP collector owned by the harness
- Scenario execution for the first pragmatic wave
- Coverage reporting as:
  - overall score
  - channel scores
  - fixture scores
  - scenario details

Out of scope for this version:

- `errly-backend` participation in the metric
- non-Spring runtimes
- messaging fixtures unless explicitly added in a later wave
- logs, tracing, profiling, or product UX
- retry-heavy collector semantics

## High-Level Structure

Add a new top-level Maven package:

- `errly-test/pom.xml`
- `errly-test/errly-test-harness`
- `errly-test/errly-test-spring-boot2`
- `errly-test/errly-test-spring-boot3`

### errly-test

Acts as the aggregator module for capture coverage testing.

### errly-test-harness

Owns the reusable test infrastructure:

- scenario model
- capture channel model
- test collector HTTP server
- event counting and correlation
- timeout handling
- score calculation
- console and JSON reports

### errly-test-spring-boot2

Contains a minimal Spring Boot 2 fixture app with deterministic failure triggers for the selected channels.

### errly-test-spring-boot3

Contains the equivalent Spring Boot 3 fixture app.

## Measurement Model

Coverage is measured by scenario and then rolled up.

### Channel

A channel represents a capture source that the SDK claims to support.

Initial channels:

- `http_mvc`
- `manual_capture`
- `uncaught_thread`
- `async`
- `executor`
- `scheduled`

### Scenario

A scenario is one deterministic way to produce a known error for a single channel.

Each scenario defines:

- `id`
- `channel`
- `fixture`
- `expectedEvents`
- `timeout`
- trigger mechanism
- matching rule for collector-side counting

### Event correlation

Each generated error must include a scenario marker so the collector can count only the intended events for that scenario.

The marker may be embedded in the exception message or another stable field already sent by the SDK. V1 should prefer the simplest path that does not require backend changes.

### Scores

Per scenario:

`scenario coverage = receivedEvents / expectedEvents`

Per channel:

`channel coverage = sum(receivedEvents for channel) / sum(expectedEvents for channel)`

Per fixture:

`fixture coverage = sum(receivedEvents for fixture) / sum(expectedEvents for fixture)`

Overall:

`overall coverage = total receivedEvents / total expectedEvents`

## Collector Design

The collector is a lightweight local HTTP server started by the harness.

Responsibilities:

- accept Errly SDK HTTP events
- store raw received payloads in memory for the active test run
- group events by scenario marker
- expose counts to the runner
- avoid deduplication in V1

The collector is intentionally simple. It is not meant to simulate the full backend.

Reasons:

- the metric should measure SDK capture, not backend behavior
- failures in persistence or dashboard code must not distort the score
- iteration on SDK coverage should stay fast and deterministic

## Fixture Design

Each fixture is a runnable Spring Boot app configured to point the Errly SDK to the harness collector.

Each fixture exposes deterministic triggers for the selected channels.

### Required scenarios for V1

#### http_mvc_unhandled

A request endpoint throws an unhandled exception that should be captured automatically by the SDK HTTP error flow.

#### manual_capture

A request or internal trigger explicitly calls the SDK manual capture API for an exception.

#### uncaught_thread

A spawned thread throws an exception without local handling so the SDK uncaught exception integration can capture it.

#### async_void

A Spring `@Async` method fails in a way that should be captured by the SDK integration for async execution.

#### executor_submit

A task submitted through an executor fails in a way that should be captured by the SDK integration for executor-based work.

#### scheduled

A scheduled task fails and should be captured by the SDK scheduler integration.

## Runner Design

The harness runner orchestrates the full flow:

1. start the collector
2. start the target fixture
3. reset collector state
4. trigger one scenario
5. wait until expected events arrive or timeout expires
6. record `expected`, `received`, `missed`
7. continue to the next scenario
8. emit reports

Rules:

- scenario failures do not abort the entire run
- every run produces a report, even when coverage is partial
- timeouts are explicit and scenario-specific
- counting is exact for the scenario marker, not approximate

## Reporting

V1 produces two outputs:

### Console report

Human-readable summary showing:

- fixture overall coverage
- channel coverage per fixture
- scenario-by-scenario counts
- final overall coverage

Example shape:

- `spring-boot3 overall: 5/6 = 83%`
- `http_mvc: 10/10 = 100%`
- `async: 6/10 = 60%`

### JSON report

Machine-readable artifact for CI and future regressions.

Minimum fields:

- run timestamp
- fixture results
- channel results
- scenario results
- total expected
- total received
- total missed
- overall coverage

## SDK Contract Impact

This design assumes the SDK can point to a custom collector URL during tests.

This design also assumes the first pragmatic wave will expose enough deterministic capture points to be tested:

- automatic MVC capture
- manual capture API
- uncaught thread capture
- async capture
- executor capture
- scheduled capture

If a channel cannot be observed deterministically, it should not be scored until the SDK exposes a reliable integration point.

## Error Handling

The harness must distinguish between:

- scenario trigger failure
- no event captured
- transport failure to collector
- collector timeout

These states should be visible in scenario details so missed coverage is diagnosable.

## Testing Strategy

The `errly-test` package should test itself at two levels.

### Harness tests

Validate:

- collector request acceptance
- event matching by scenario marker
- score calculations
- timeout behavior
- JSON report structure

### Fixture coverage runs

Validate:

- each declared scenario can be triggered
- each scenario produces the expected collector count
- the reported coverage matches the raw counts

## Success Criteria

The first implementation is successful when:

- `errly-test` exists as a top-level package
- Spring Boot 2 and 3 fixtures run against a shared harness collector
- the V1 pragmatic channels are scored
- the run outputs both console and JSON reports
- the project has an objective baseline for SDK capture coverage

## Future Evolution

This design should grow by adding:

- new fixture modules for additional runtimes
- new channels such as messaging and reactive server flows
- regression thresholds in CI
- longitudinal comparison across SDK versions

The V1 structure must therefore stay modular and avoid embedding all logic in a single fixture app.
