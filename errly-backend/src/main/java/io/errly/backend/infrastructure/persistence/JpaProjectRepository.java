package io.errly.backend.infrastructure.persistence;

import io.errly.backend.domain.Project;
import io.errly.backend.domain.port.ProjectRepositoryPort;
import io.errly.backend.repository.ProjectRepository;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import java.util.Optional;

@Repository
public class JpaProjectRepository implements ProjectRepositoryPort {

    private final ProjectRepository springRepo;

    public JpaProjectRepository(ProjectRepository springRepo) {
        this.springRepo = springRepo;
    }

    @Override
    public Project save(Project project) {
        return springRepo.save(project);
    }

    @Override
    public List<Project> findByUserId(String userId) {
        return springRepo.findByUserId(userId);
    }

    @Override
    public Optional<Project> findById(String id) {
        return springRepo.findById(id);
    }

    @Override
    public Optional<Project> findByIdWithAlertEmails(String id) {
        return springRepo.findByIdWithAlertEmails(id);
    }

    @Override
    @Transactional
    public void deleteById(String id) {
        springRepo.deleteById(id);
    }

    @Override
    @Transactional
    public void deleteByUserId(String userId) {
        springRepo.deleteByUserId(userId);
    }
}
