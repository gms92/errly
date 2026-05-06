package io.errly.backend.domain.port;

import io.errly.backend.domain.Project;
import java.util.List;
import java.util.Optional;

public interface ProjectRepositoryPort {
    Project save(Project project);
    List<Project> findByUserId(String userId);
    Optional<Project> findById(String id);
    Optional<Project> findByIdWithAlertEmails(String id);
    void deleteById(String id);
    void deleteByUserId(String userId);
}
