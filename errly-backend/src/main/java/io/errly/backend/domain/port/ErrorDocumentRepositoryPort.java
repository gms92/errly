package io.errly.backend.domain.port;

import io.errly.backend.domain.ErrorDocument;
import java.util.List;
import java.util.Optional;

public interface ErrorDocumentRepositoryPort {
    Optional<ErrorDocument> findById(String id);
    Optional<ErrorDocument> findByProjectIdAndFingerprint(String projectId, String fingerprint);
    List<ErrorDocument> findByProjectIdOrderByLastSeenAtDesc(String projectId);
    ErrorDocument save(ErrorDocument errorDocument);
}
