package com.krikbuzz.backend.auth;

/** One row of the users table. passwordHash must never be sent to the client. */
public record User(long id, String email, String name, String role, String passwordHash) {
}