package com.krikbuzz.backend.auth;

/** What signup and login return: {token, user}. The password hash is never included. */
public record AuthResponse(String token, UserView user) {

    /** The safe, public view of a user. */
    public record UserView(long id, String email, String name, String role) {
        static UserView from(User user) {
            return new UserView(user.id(), user.email(), user.name(), user.role());
        }
    }
}