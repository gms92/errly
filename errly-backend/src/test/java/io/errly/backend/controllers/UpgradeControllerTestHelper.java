package io.errly.backend.controllers;

class UpgradeControllerTestHelper {

    static io.errly.backend.domain.User user(String id, String email) {
        io.errly.backend.domain.User user = new io.errly.backend.domain.User();
        user.setEmail(email);
        try {
            var field = io.errly.backend.domain.User.class.getDeclaredField("id");
            field.setAccessible(true);
            field.set(user, id);
            return user;
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}
