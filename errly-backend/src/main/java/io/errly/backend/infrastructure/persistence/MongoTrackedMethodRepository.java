package io.errly.backend.infrastructure.persistence;

import io.errly.backend.domain.TrackedMethodDocument;
import io.errly.backend.domain.port.TrackedMethodRepositoryPort;
import io.errly.backend.repository.TrackedMethodRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public class MongoTrackedMethodRepository implements TrackedMethodRepositoryPort {

    private final TrackedMethodRepository springRepo;

    public MongoTrackedMethodRepository(TrackedMethodRepository springRepo) {
        this.springRepo = springRepo;
    }

    @Override
    public Optional<TrackedMethodDocument> findByProjectIdAndClassNameAndMethodName(String projectId, String className, String methodName) {
        return springRepo.findByProjectIdAndClassNameAndMethodName(projectId, className, methodName);
    }

    @Override
    public Optional<TrackedMethodDocument> findById(String id) {
        return springRepo.findById(id);
    }

    @Override
    public List<TrackedMethodDocument> findByProjectIdOrderByLastSeenAtDesc(String projectId) {
        return springRepo.findByProjectIdOrderByLastSeenAtDesc(projectId);
    }

    @Override
    public TrackedMethodDocument save(TrackedMethodDocument document) {
        return springRepo.save(document);
    }
}
