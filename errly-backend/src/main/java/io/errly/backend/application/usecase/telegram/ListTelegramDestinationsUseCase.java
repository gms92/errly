package io.errly.backend.application.usecase.telegram;

import io.errly.backend.domain.TelegramConnection;
import io.errly.backend.domain.User;
import io.errly.backend.domain.port.TelegramConnectionRepositoryPort;
import io.errly.backend.domain.port.UserRepositoryPort;
import io.errly.backend.infrastructure.telegram.TelegramApiClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class ListTelegramDestinationsUseCase {

    private static final Logger log = LoggerFactory.getLogger(ListTelegramDestinationsUseCase.class);

    private final UserRepositoryPort userRepo;
    private final TelegramConnectionRepositoryPort repo;
    private final TelegramApiClient telegramApiClient;

    public ListTelegramDestinationsUseCase(UserRepositoryPort userRepo,
                                           TelegramConnectionRepositoryPort repo,
                                           TelegramApiClient telegramApiClient) {
        this.userRepo = userRepo;
        this.repo = repo;
        this.telegramApiClient = telegramApiClient;
    }

    public record Input(String userEmail) {}
    public record Destination(String id, String title, String type) {}
    public record Output(List<Destination> destinations) {}

    public Output execute(Input input) {
        log.info("Listing Telegram destinations userEmail={}", input.userEmail());
        User user = userRepo.findByEmail(input.userEmail()).orElseThrow();
        TelegramConnection connection = repo.findByUserId(user.getId())
                .orElseThrow(() -> new IllegalStateException("Telegram connection not found"));
        log.info("Telegram connection found for destination listing userId={} telegramUserId={} username={}",
                user.getId(), connection.getTelegramUserId(), connection.getTelegramUsername());

        List<Destination> destinations = telegramApiClient.listDestinations(connection.getTelegramUserId()).stream()
                .map(destination -> new Destination(destination.id(), destination.title(), destination.type()))
                .toList();
        log.info("Telegram destinations listed userId={} telegramUserId={} destinationCount={}",
                user.getId(), connection.getTelegramUserId(), destinations.size());
        return new Output(destinations);
    }
}
