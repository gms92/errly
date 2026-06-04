package io.errly.backend.application.usecase.telegram;

import io.errly.backend.domain.Project;
import io.errly.backend.domain.User;
import io.errly.backend.domain.port.ProjectRepositoryPort;
import io.errly.backend.domain.port.TelegramConnectionRepositoryPort;
import io.errly.backend.domain.port.UserRepositoryPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class DisconnectTelegramConnectionUseCase {

    private static final Logger log = LoggerFactory.getLogger(DisconnectTelegramConnectionUseCase.class);

    private final UserRepositoryPort userRepo;
    private final TelegramConnectionRepositoryPort repo;
    private final ProjectRepositoryPort projectRepository;

    public DisconnectTelegramConnectionUseCase(UserRepositoryPort userRepo,
                                               TelegramConnectionRepositoryPort repo,
                                               ProjectRepositoryPort projectRepository) {
        this.userRepo = userRepo;
        this.repo = repo;
        this.projectRepository = projectRepository;
    }

    public record Input(String userEmail) {}

    public void execute(Input input) {
        log.info("Disconnecting Telegram connection userEmail={}", input.userEmail());
        User user = userRepo.findByEmail(input.userEmail()).orElseThrow();
        clearTelegramConfiguration(user.getId());
        repo.deleteByUserId(user.getId());
        log.info("Telegram connection disconnected userId={}", user.getId());
    }

    private void clearTelegramConfiguration(String userId) {
        for (Project project : projectRepository.findByUserId(userId)) {
            if (!project.isTelegramAlertsEnabled()
                    && project.getTelegramChatId() == null
                    && project.getTelegramChatTitle() == null
                    && project.getTelegramChatType() == null) {
                continue;
            }
            project.setTelegramAlertsEnabled(false);
            project.setTelegramChatId(null);
            project.setTelegramChatTitle(null);
            project.setTelegramChatType(null);
            projectRepository.save(project);
        }
    }
}
