package io.errly.backend.application.usecase.billing;

import io.errly.backend.domain.port.SubscriptionRepositoryPort;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GetProBetaStatusUseCaseTest {

    @Test
    void reportsFullWhenTwentyActiveProSubscriptionsExist() {
        SubscriptionRepositoryPort subscriptionRepo = mock(SubscriptionRepositoryPort.class);
        when(subscriptionRepo.countActiveProSubscriptions()).thenReturn(20L);

        var useCase = new GetProBetaStatusUseCase(subscriptionRepo);
        var output = useCase.execute();

        assertThat(output.capacity()).isEqualTo(20);
        assertThat(output.activeCount()).isEqualTo(20);
        assertThat(output.full()).isTrue();
        assertThat(output.remainingSlots()).isZero();
    }

    @Test
    void reportsRemainingSlotsWhenBetaIsNotFull() {
        SubscriptionRepositoryPort subscriptionRepo = mock(SubscriptionRepositoryPort.class);
        when(subscriptionRepo.countActiveProSubscriptions()).thenReturn(7L);

        var useCase = new GetProBetaStatusUseCase(subscriptionRepo);
        var output = useCase.execute();

        assertThat(output.full()).isFalse();
        assertThat(output.remainingSlots()).isEqualTo(13);
    }
}
