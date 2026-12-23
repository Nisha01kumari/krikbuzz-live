package com.krikbuzz.backend.auth;

/** The logged-in user, as read from a verified token. */
public record AuthUser(long id, String role) {
}