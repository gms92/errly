package io.errly.backend.config;

import io.errly.backend.domain.Plan;

public record LocalDevAccount(
        String label,
        String email,
        String password,
        Plan plan
) {
}
