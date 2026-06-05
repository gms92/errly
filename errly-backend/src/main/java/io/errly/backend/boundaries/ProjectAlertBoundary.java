package io.errly.backend.boundaries;

import io.errly.backend.application.usecase.project.UpdateAlertSettingsUseCase;
import io.errly.backend.domain.port.UserRepositoryPort;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.security.Principal;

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
    public ResponseEntity<?> updateAlertSettings(
            @PathVariable String id,
            @RequestBody @Valid UpdateAlertSettingsRequest request,
            Principal principal) {

        String userId = userRepo.findByEmail(principal.getName()).orElseThrow().getId();
        try {
            updateAlertSettingsUseCase.execute(
                new UpdateAlertSettingsUseCase.Input(id, userId, request.getAlertEmailsEnabled(),
                    request.getAlertEmails(),
                    request.getSlackAlertsEnabled(),
                    request.getSlackChannelId(),
                    request.getSlackChannelName(),
                    request.getDiscordAlertsEnabled(),
                    request.getDiscordGuildId(),
                    request.getDiscordGuildName(),
                    request.getDiscordChannelId(),
                    request.getDiscordChannelName(),
                    request.getTelegramAlertsEnabled(),
                    request.getTelegramChatId(),
                    request.getTelegramChatTitle(),
                    request.getTelegramChatType())
            );
            return ResponseEntity.ok().build();
        } catch (SecurityException e) {
            // retornar 404 em ambos os casos — não revelar existência de projetos alheios
            return ResponseEntity.notFound().build();
        } catch (IllegalArgumentException e) {
            if (e.getMessage() != null && e.getMessage().startsWith("Project not found")) {
                return ResponseEntity.notFound().build();
            }
            return ResponseEntity.badRequest().body(new ErrorResponse(e.getMessage()));
        } catch (IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(new ErrorResponse(e.getMessage()));
        }
    }

    private record ErrorResponse(String message) {}
}
