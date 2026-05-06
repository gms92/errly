package io.errly.backend.repository;

import io.errly.backend.domain.Project;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;

public interface ProjectRepository extends JpaRepository<Project, String> {
    List<Project> findByUserId(String userId);

    @Query("select p from Project p left join fetch p.alertEmails where p.id = :id")
    Optional<Project> findByIdWithAlertEmails(@Param("id") String id);

    @org.springframework.transaction.annotation.Transactional
    void deleteByUserId(String userId);
}
