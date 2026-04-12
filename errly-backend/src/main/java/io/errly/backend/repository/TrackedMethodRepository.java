package io.errly.backend.repository;

import io.errly.backend.domain.TrackedMethodDocument;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface TrackedMethodRepository extends MongoRepository<TrackedMethodDocument, String> {
    Optional<TrackedMethodDocument> findByProjectIdAndClassNameAndMethodName(String projectId, String className, String methodName);
    List<TrackedMethodDocument> findByProjectIdOrderByLastSeenAtDesc(String projectId);
}
