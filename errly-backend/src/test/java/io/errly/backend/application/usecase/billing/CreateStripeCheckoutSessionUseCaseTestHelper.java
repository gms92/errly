package io.errly.backend.application.usecase.billing;

import io.errly.backend.domain.User;

final class CreateStripeCheckoutSessionUseCaseTestHelper {

    private CreateStripeCheckoutSessionUseCaseTestHelper() {}

    static User user(String id, String email) {
        User user = new User();
        user.setEmail(email);
        try {
            var field = User.class.getDeclaredField("id");
            field.setAccessible(true);
            field.set(user, id);
            return user;
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}
