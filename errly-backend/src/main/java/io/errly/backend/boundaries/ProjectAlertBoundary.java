package io.errly.backend.boundaries;

import io.errly.backend.application.usecase.project.UpdateAlertSettingsUseCase;
import io.errly.backend.domain.port.UserRepositoryPort;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/projects")
public class ProjectAlertBoundary {

    private final UpdateAlertSettingsUseCase updateAlertSettingsUseCase;
    private final UserRepositoryPort userRepo;

    public ProjectAlertBoundary(UpdateAlertSettingsUseCase updateAlertSettingsUseCase, UserRepositoryPort userRepo) {
        this.updateAlertSettingsUseCase = updateAlertSettingsUseCase;
        this.userRepo = userRepo;
    }

    @PatchMapping("/{id}/alerts")
    public ResponseEntity<Void> updateAlertSettings(
            @PathVariable String id,
            @RequestBody @Valid UpdateAlertSettingsRequest request,
            @AuthenticationPrincipal UserDetails userDetails) {

        String userId = userRepo.findByEmail(userDetails.getUsername()).orElseThrow().getId();
        try {
            updateAlertSettingsUseCase.execute(
                new UpdateAlertSettingsUseCase.Input(id, userId, request.isAlertEmailsEnabled(),
                    request.isTrackedMethodAlertEmailsEnabled(),
                    request.getAlertEmails() != null ? request.getAlertEmails() : List.of())
            );
            return ResponseEntity.ok().build();
        } catch (IllegalArgumentException | SecurityException e) {
            // retornar 404 em ambos os casos — não revelar existência de projetos alheios
            return ResponseEntity.notFound().build();
        }
    }
}
