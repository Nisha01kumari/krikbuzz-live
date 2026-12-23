package com.krikbuzz.backend.auth;

import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

/** Reads and writes the users table with plain SQL (no JPA). */
@Repository
public class UserRepository {

    private final JdbcClient jdbc;

    public UserRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<User> findByEmail(String email) {
        return jdbc.sql("SELECT id, email, name, role, password_hash FROM users WHERE email = :email")
                .param("email", email)
                .query((rs, rowNum) -> new User(
                        rs.getLong("id"),
                        rs.getString("email"),
                        rs.getString("name"),
                        rs.getString("role"),
                        rs.getString("password_hash")))
                .optional();
    }

    /**
     * Inserts a user. If the email already exists, the UNIQUE constraint makes MySQL fail
     * and Spring throws DuplicateKeyException; AuthService turns that into HTTP 409.
     */
    public User insert(String email, String name, String passwordHash, String role) {
        KeyHolder keys = new GeneratedKeyHolder();
        jdbc.sql("INSERT INTO users (email, name, password_hash, role) "
                        + "VALUES (:email, :name, :hash, :role)")
                .param("email", email)
                .param("name", name)
                .param("hash", passwordHash)
                .param("role", role)
                .update(keys);
        return new User(keys.getKey().longValue(), email, name, role, passwordHash);
    }
}