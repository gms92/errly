package io.errly.backend.infrastructure.llm;

import io.errly.backend.domain.ErrorAnalysisCategories;
import io.errly.backend.domain.ErrorDocument;

import java.util.Locale;
import java.util.Set;

public class ErrorAnalysisCategoryGuesser {

    private static final Set<String> CLIENT_INPUT_EXCEPTIONS = Set.of(
            "org.springframework.web.bind.methodargumentnotvalidexception",
            "org.springframework.validation.bindexception",
            "jakarta.validation.constraintviolationexception",
            "org.springframework.web.method.annotation.methodargumenttypemismatchexception",
            "org.springframework.http.converter.httpmessagenotreadableexception",
            "org.springframework.web.bind.missingservletrequestparameterexception",
            "org.springframework.web.bind.servletrequestbindingexception"
    );
    private static final Set<String> EXTERNAL_DEPENDENCY_MARKERS = Set.of(
            "feignexception", "webclientresponseexception", "restclientexception",
            "sockettimeoutexception", "httpservererrorexception", "httpclienterrorexception"
    );
    private static final Set<String> CONFIGURATION_MARKERS = Set.of(
            "connectexception", "unknownhostexception", "cannotgetjdbcconnectionexception",
            "sqltransientconnectionexception", "authenticationexception", "mongotimeoutexception"
    );

    public String guess(ErrorDocument error) {
        String exceptionClass = normalize(error.getExceptionClass());
        String message = normalize(error.getMessage());
        String stacktrace = normalize(error.getStacktrace());

        if (CLIENT_INPUT_EXCEPTIONS.contains(exceptionClass)) {
            return ErrorAnalysisCategories.CLIENT_INPUT_ERROR;
        }
        if (containsAny(exceptionClass, message, stacktrace, CONFIGURATION_MARKERS)) {
            return ErrorAnalysisCategories.CONFIGURATION_OR_ENVIRONMENT_ERROR;
        }
        if (containsAny(exceptionClass, message, stacktrace, EXTERNAL_DEPENDENCY_MARKERS)) {
            return ErrorAnalysisCategories.EXTERNAL_DEPENDENCY_ERROR;
        }
        if (exceptionClass.contains("nullpointerexception")
                || exceptionClass.contains("illegalstateexception")
                || exceptionClass.contains("illegalargumentexception")
                || exceptionClass.contains("indexoutofboundsexception")
                || exceptionClass.contains("classcastexception")) {
            return ErrorAnalysisCategories.BACKEND_BUG;
        }
        return ErrorAnalysisCategories.UNKNOWN_NEEDS_INVESTIGATION;
    }

    private boolean containsAny(String exceptionClass, String message, String stacktrace, Set<String> markers) {
        for (String marker : markers) {
            if (exceptionClass.contains(marker) || message.contains(marker) || stacktrace.contains(marker)) {
                return true;
            }
        }
        return false;
    }

    private String normalize(String value) {
        return value == null ? "" : value.toLowerCase(Locale.ROOT);
    }
}
