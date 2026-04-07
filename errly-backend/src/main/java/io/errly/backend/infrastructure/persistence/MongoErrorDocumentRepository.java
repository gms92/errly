package io.errly.backend.infrastructure.persistence;

import io.errly.backend.domain.ErrorDocument;
import io.errly.backend.domain.port.ErrorDocumentRepositoryPort;
import io.errly.backend.repository.ErrorDocumentRepository;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import java.util.Optional;

@Repository
public class MongoErrorDocumentRepository implements ErrorDocumentRepositoryPort {

    private final ErrorDocumentRepository springRepo;

    public MongoErrorDocumentRepository(ErrorDocumentRepository springRepo) {
        this.springRepo = springRepo;
    }

    @Override
    public Optional<ErrorDocument> findById(String id) {
        return springRepo.findById(id);
    }

    @Override
    public Optional<ErrorDocument> findByProjectIdAndTopClassAndTopMethodAndTopLine(String projectId, String topClass, String topMethod, int topLine) {
        return springRepo.findByProjectIdAndTopClassAndTopMethodAndTopLine(projectId, topClass, topMethod, topLine);
    }

    @Override
    public List<ErrorDocument> findByProjectIdOrderByLastSeenAtDesc(String projectId) {
        return springRepo.findByProjectIdOrderByLastSeenAtDesc(projectId);
    }

    @Override
    public ErrorDocument save(ErrorDocument errorDocument) {
        return springRepo.save(errorDocument);
    }

    @Override
    @Transactional
    public void deleteByProjectId(String projectId) {
        springRepo.deleteByProjectId(projectId);
    }
}
