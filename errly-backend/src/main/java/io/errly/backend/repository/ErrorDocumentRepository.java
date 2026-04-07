package io.errly.backend.repository;

import io.errly.backend.domain.ErrorDocument;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface ErrorDocumentRepository extends MongoRepository<ErrorDocument, String> {
    List<ErrorDocument> findByProjectIdOrderByLastSeenAtDesc(String projectId);
    Optional<ErrorDocument> findByProjectIdAndTopClassAndTopMethodAndTopLine(
        String projectId, String topClass, String topMethod, int topLine);
    void deleteByProjectId(String projectId);
}
