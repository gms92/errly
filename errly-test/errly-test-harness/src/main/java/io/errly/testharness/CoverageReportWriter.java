package io.errly.testharness;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

public final class CoverageReportWriter {

    private static final ObjectMapper MAPPER = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

    private CoverageReportWriter() {
    }

    public static String toJson(CoverageReport report) throws Exception {
        return MAPPER.writeValueAsString(report);
    }

    public static String toConsole(CoverageReport report) {
        StringBuilder builder = new StringBuilder();
        builder.append("overall: ")
                .append(report.overallReceived())
                .append("/")
                .append(report.overallExpected())
                .append(" = ")
                .append(report.overallCoverage());

        report.fixtureCoverage().forEach((fixture, coverage) ->
                builder.append(System.lineSeparator()).append(fixture).append(": ").append(coverage));
        report.channelCoverage().forEach((channel, coverage) ->
                builder.append(System.lineSeparator()).append(channel).append(": ").append(coverage));

        for (ScenarioResult result : report.scenarioResults()) {
            builder.append(System.lineSeparator())
                    .append(result.scenario().id())
                    .append(" [").append(result.scenario().fixture()).append("]: ")
                    .append(result.receivedEvents()).append("/").append(result.expectedEvents());
            if (result.failureReason() != null) {
                builder.append(" (").append(result.failureReason()).append(")");
            }
        }

        return builder.toString();
    }
}
