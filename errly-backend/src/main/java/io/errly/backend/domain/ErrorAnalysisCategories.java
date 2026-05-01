package io.errly.backend.domain;

import java.util.Set;

public final class ErrorAnalysisCategories {

    public static final String CLIENT_INPUT_ERROR = "Client Input Error";
    public static final String BACKEND_BUG = "Backend Bug";
    public static final String EXTERNAL_DEPENDENCY_ERROR = "External Dependency Error";
    public static final String CONFIGURATION_OR_ENVIRONMENT_ERROR = "Configuration / Environment Error";
    public static final String UNKNOWN_NEEDS_INVESTIGATION = "Unknown / Needs Investigation";

    public static final Set<String> ALL = Set.of(
            CLIENT_INPUT_ERROR,
            BACKEND_BUG,
            EXTERNAL_DEPENDENCY_ERROR,
            CONFIGURATION_OR_ENVIRONMENT_ERROR,
            UNKNOWN_NEEDS_INVESTIGATION
    );

    private ErrorAnalysisCategories() {
    }
}
