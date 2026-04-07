package io.errly.backend.repository;

import io.errly.backend.domain.Project;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ProjectRepository extends JpaRepository<Project, String> {
    List<Project> findByUserId(String userId);

    @org.springframework.transaction.annotation.Transactional
    void deleteByUserId(String userId);
}
