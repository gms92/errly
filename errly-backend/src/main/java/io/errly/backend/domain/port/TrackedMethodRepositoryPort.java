package io.errly.backend.domain.port;

import io.errly.backend.domain.TrackedMethodDocument;

import java.util.List;
import java.util.Optional;

public interface TrackedMethodRepositoryPort {
    Optional<TrackedMethodDocument> findByProjectIdAndClassNameAndMethodName(String projectId, String className, String methodName);
    Optional<TrackedMethodDocument> findById(String id);
    List<TrackedMethodDocument> findByProjectIdOrderByLastSeenAtDesc(String projectId);
    TrackedMethodDocument save(TrackedMethodDocument document);
}
