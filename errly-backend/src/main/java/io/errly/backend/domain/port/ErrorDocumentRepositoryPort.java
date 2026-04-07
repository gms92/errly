package io.errly.backend.domain.port;

import io.errly.backend.domain.ErrorDocument;
import java.util.List;
import java.util.Optional;

public interface ErrorDocumentRepositoryPort {
    Optional<ErrorDocument> findById(String id);
    Optional<ErrorDocument> findByProjectIdAndTopClassAndTopMethodAndTopLine(String projectId, String topClass, String topMethod, int topLine);
    List<ErrorDocument> findByProjectIdOrderByLastSeenAtDesc(String projectId);
    ErrorDocument save(ErrorDocument errorDocument);
    void deleteByProjectId(String projectId);
}
